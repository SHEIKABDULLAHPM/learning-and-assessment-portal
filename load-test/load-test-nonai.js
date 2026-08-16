const http = require('http');
const https = require('https');
const { URL } = require('url');

// Corrected non-AI load test — drives the REAL student flow:
//   login (cookies) -> assessment load -> book slot -> start session ->
//   start-exam (session token) -> heartbeats -> mcq answer -> finish
// Uses a desktop User-Agent because /proctoring/sessions/start and
// /sessions/{id}/start-exam are desktop-gated.

const BASE_URL = process.env.BASE_URL || 'http://localhost:3000/assessment/api';
const CONCURRENT_USERS = parseInt(process.env.CONCURRENT_USERS || '500', 10);
const DURATION_SECONDS = parseInt(process.env.DURATION_SECONDS || '150', 10);
const RAMP_UP_SECONDS = parseInt(process.env.RAMP_UP_SECONDS || '25', 10);
const ASSESSMENT_ID = parseInt(process.env.ASSESSMENT_ID || '2', 10);
const COURSE_ID = parseInt(process.env.COURSE_ID || '2', 10);
const MCQ_QUESTION_ID = parseInt(process.env.MCQ_QUESTION_ID || '447', 10);
// Exact option string from assessment_questions.options_json for question 447.
const MCQ_OPTION = process.env.MCQ_OPTION || 'Objects are stored in heap memory and referenced from the stack.';

const DESKTOP_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36';

const stats = {
  totalRequests: 0,
  successfulRequests: 0,
  failedRequests: 0,
  responseTimes: [],
  errorsByCode: {},
  endpoints: {},
  startTime: null,
  endTime: null,
};

// BASE_URL with a trailing slash so relative paths append cleanly
// ('auth/login' -> /assessment/api/auth/login, never /assessment/auth/login).
const BASE_URL_DIR = BASE_URL.replace(/\/?$/, '/');

function httpRequest(method, path, body = null, cookie = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(path.replace(/^\//, ''), BASE_URL_DIR);
    const options = {
      hostname: url.hostname,
      port: url.port || 3000,
      path: url.pathname + url.search,
      method,
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        'User-Agent': DESKTOP_UA,
        ...(cookie ? { Cookie: cookie } : {}),
      },
      timeout: 30000,
    };
    const req = (url.protocol === 'https:' ? https : http).request(options, (res) => {
      let data = '';
      res.on('data', (chunk) => { data += chunk; });
      res.on('end', () => {
        resolve({ status: res.statusCode, body: data, headers: res.headers });
      });
    });
    req.on('error', (err) => reject(err));
    req.on('timeout', () => { req.destroy(); reject(new Error('Request timeout')); });
    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

function recordRequest(endpoint, startTime, statusCode, error = null) {
  const duration = Date.now() - startTime;
  stats.totalRequests++;
  stats.responseTimes.push(duration);
  if (!stats.endpoints[endpoint]) {
    stats.endpoints[endpoint] = { count: 0, errors: 0, totalDuration: 0, durations: [] };
  }
  stats.endpoints[endpoint].count++;
  stats.endpoints[endpoint].totalDuration += duration;
  stats.endpoints[endpoint].durations.push(duration);
  if (error || statusCode >= 400) {
    stats.failedRequests++;
    stats.endpoints[endpoint].errors++;
    const code = error ? 'ERROR' : String(statusCode);
    stats.errorsByCode[code] = (stats.errorsByCode[code] || 0) + 1;
  } else {
    stats.successfulRequests++;
  }
}

function extractCookie(setCookieHeaders, name) {
  if (!setCookieHeaders) return null;
  const list = Array.isArray(setCookieHeaders) ? setCookieHeaders : [setCookieHeaders];
  for (const sc of list) {
    const m = sc.match(new RegExp('(?:^|;)\\s*' + name + '=([^;]+)'));
    if (m) return m[1];
  }
  return null;
}

function slotIndexForNow() {
  const h = new Date().getHours();
  // Slots start at 09:00; slotIndex N => (8 + N):00 for N hours.
  let idx = h - 9 + 1;
  if (idx < 1) idx = 1;
  if (idx > 14) idx = 14;
  return idx;
}

async function login(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/auth/login', {
      email: user.email,
      password: user.password,
    });
    recordRequest('POST /auth/login', start, res.status);
    if (res.status === 200) {
      user.accessToken = extractCookie(res.headers['set-cookie'], 'access_token');
      user.refreshToken = extractCookie(res.headers['set-cookie'], 'refresh_token');
      user.cookie = `access_token=${user.accessToken}; refresh_token=${user.refreshToken}`;
      return true;
    }
    return false;
  } catch (err) {
    recordRequest('POST /auth/login', start, 0, err.message);
    return false;
  }
}

async function bookSlot(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/assessments/${ASSESSMENT_ID}/book`,
      { slotDate: new Date().toISOString().slice(0, 10), slotIndex: slotIndexForNow() },
      user.cookie);
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/book`, start, res.status);
    if (res.status === 201) return true;
    // Idempotent: an active booking already exists -> proceed (slot is usable).
    if (res.status === 409 && /already have an active booking/i.test(res.body)) return true;
    // Transient lock conflict / full -> caller retries with backoff.
    return false;
  } catch (err) {
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/book`, start, 0, err.message);
    return false;
  }
}

async function startSession(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/proctoring/sessions/start',
      { assessmentId: ASSESSMENT_ID, webcamReady: false, screenReady: true },
      user.cookie);
    recordRequest('POST /proctoring/sessions/start', start, res.status);
    if (res.status === 200 || res.status === 201) {
      try { user.sessionId = JSON.parse(res.body).sessionId; } catch { }
      return !!user.sessionId;
    }
    return false;
  } catch (err) {
    recordRequest('POST /proctoring/sessions/start', start, 0, err.message);
    return false;
  }
}

async function startExam(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/proctoring/sessions/${user.sessionId}/start-exam`, null, user.cookie);
    recordRequest('POST /proctoring/sessions/{sid}/start-exam', start, res.status);
    if (res.status === 200) {
      try {
        const data = JSON.parse(res.body);
        user.sessionToken = data.sessionToken || data.token || null;
      } catch { }
      return !!user.sessionToken;
    }
    return false;
  } catch (err) {
    recordRequest('POST /proctoring/sessions/{sid}/start-exam', start, 0, err.message);
    return false;
  }
}

async function heartbeat(user) {
  const start = Date.now();
  try {
    // X-Session-Token is a request header (not a cookie) — send it directly.
    const url = new URL(`proctoring/sessions/${user.sessionId}/heartbeat`.replace(/^\//, ''), BASE_URL_DIR);
    const options = {
      hostname: url.hostname, port: url.port || 3000,
      path: url.pathname, method: 'POST',
      headers: {
        'Content-Type': 'application/json', 'Accept': 'application/json',
        'User-Agent': DESKTOP_UA, Cookie: user.cookie,
        'X-Session-Token': user.sessionToken,
      },
      timeout: 30000,
    };
    const final = await new Promise((resolve, reject) => {
      const req = (url.protocol === 'https:' ? https : http).request(options, (r) => {
        let d = '';
        r.on('data', (c) => { d += c; });
        r.on('end', () => resolve({ status: r.statusCode, body: d }));
      });
      req.on('error', reject);
      req.on('timeout', () => { req.destroy(); reject(new Error('Request timeout')); });
      req.end(JSON.stringify({ clientTimestamp: Date.now(), deviceState: 'active', networkState: 'connected' }));
    });
    recordRequest('POST /proctoring/sessions/{sid}/heartbeat', start, final.status);
    return final.status === 200;
  } catch (err) {
    recordRequest('POST /proctoring/sessions/{sid}/heartbeat', start, 0, err.message);
    return false;
  }
}

async function loadAssessment(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/assessments/${ASSESSMENT_ID}`, null, user.cookie);
    recordRequest(`GET /assessments/${ASSESSMENT_ID}`, start, res.status);
    return res.status === 200;
  } catch (err) {
    recordRequest(`GET /assessments/${ASSESSMENT_ID}`, start, 0, err.message);
    return false;
  }
}

async function loadQuestions(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/assessments/${ASSESSMENT_ID}/my-questions`, null, user.cookie);
    recordRequest(`GET /assessments/${ASSESSMENT_ID}/my-questions`, start, res.status);
    return res.status === 200;
  } catch (err) {
    recordRequest(`GET /assessments/${ASSESSMENT_ID}/my-questions`, start, 0, err.message);
    return false;
  }
}

async function getPolicy(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/assessments/${ASSESSMENT_ID}/proctoring-policy`, null, user.cookie);
    recordRequest(`GET /assessments/${ASSESSMENT_ID}/proctoring-policy`, start, res.status);
    return res.status === 200;
  } catch (err) {
    recordRequest(`GET /assessments/${ASSESSMENT_ID}/proctoring-policy`, start, 0, err.message);
    return false;
  }
}

async function saveMcqAnswer(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST',
      `/assessments/${ASSESSMENT_ID}/questions/${MCQ_QUESTION_ID}/mcq-answer`,
      { selectedOption: MCQ_OPTION }, user.cookie);
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/questions/{qid}/mcq-answer`, start, res.status);
    return res.status === 200;
  } catch (err) {
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/questions/{qid}/mcq-answer`, start, 0, err.message);
    return false;
  }
}

async function finishAssessment(user) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/assessments/${ASSESSMENT_ID}/finish`, null, user.cookie);
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/finish`, start, res.status);
    return res.status === 200;
  } catch (err) {
    recordRequest(`POST /assessments/${ASSESSMENT_ID}/finish`, start, 0, err.message);
    return false;
  }
}

async function runUser(user, endTime, rampUpEnd) {
  const userStart = Date.now();
  while (Date.now() < endTime) {
    const elapsed = (Date.now() - userStart) / 1000;
    if (elapsed < RAMP_UP_SECONDS && user.id > Math.floor((elapsed / RAMP_UP_SECONDS) * CONCURRENT_USERS)) {
      await sleep(100);
      continue;
    }
    try {
      // Phase 1 — authenticate and set up.
      if (!user.accessToken) {
        if (!(await login(user))) { await sleep(800); continue; }
      }
      await loadAssessment(user);
      await getPolicy(user);
      // Book (idempotent) + start session — retry transient booking conflicts.
      let started = false;
      for (let attempt = 0; attempt < 5 && !started; attempt++) {
        if (await bookSlot(user)) {
          started = await startSession(user);
        }
        if (!started) await sleep(500 + attempt * 500);
      }
      if (!started) { user.errors++; await sleep(800); continue; }
      if (!(await startExam(user))) { user.errors++; await sleep(800); continue; }
      // Questions are served only inside the student's active exam window.
      await loadQuestions(user);

      // Phase 2 — sustained in-exam activity: heartbeats + answer saves.
      const examEnd = Math.min(Date.now() + 60000, endTime);
      let answered = false;
      while (Date.now() < examEnd) {
        await heartbeat(user);
        if (Math.random() < 0.25) await getPolicy(user);
        if (!answered && Math.random() < 0.4) {
          answered = await saveMcqAnswer(user);
        }
        await sleep(5000 + Math.random() * 3000);
      }
      await finishAssessment(user);
      user.finished = true;
      return;
    } catch (err) {
      user.errors++;
      await sleep(800);
    }
  }
}

async function main() {
  console.log(`\n=== Non-AI Load Test Configuration ===`);
  console.log(`Base URL:         ${BASE_URL}`);
  console.log(`Concurrent Users: ${CONCURRENT_USERS}`);
  console.log(`Duration:         ${DURATION_SECONDS}s (ramp ${RAMP_UP_SECONDS}s)`);
  console.log(`Assessment:       ${ASSESSMENT_ID} (non-AI), course ${COURSE_ID}`);
  console.log(`========================================\n`);

  stats.startTime = Date.now();
  const endTime = stats.startTime + DURATION_SECONDS * 1000;
  const rampUpEnd = stats.startTime + RAMP_UP_SECONDS * 1000;

  const users = [];
  for (let i = 0; i < CONCURRENT_USERS; i++) {
    users.push({
      id: i + 1,
      email: `student${i + 1}@test.com`,
      password: 'Student123',
      accessToken: null, refreshToken: null, cookie: null,
      sessionId: null, sessionToken: null,
      errors: 0, finished: false,
    });
  }

  const started = Date.now();
  await Promise.all(users.map((u) => runUser(u, endTime, rampUpEnd)));
  const elapsed = Date.now() - started;

  stats.endTime = Date.now();
  printReport(elapsed);
}

function printReport(elapsedMs) {
  const duration = elapsedMs / 1000;
  const rps = stats.totalRequests / duration;
  const sorted = [...stats.responseTimes].sort((a, b) => a - b);
  const pct = (p) => sorted[Math.floor(sorted.length * p)] || 0;
  console.log('\n=== Non-AI Load Test Results ===');
  console.log(`Wall duration:      ${duration.toFixed(1)}s`);
  console.log(`Total Requests:     ${stats.totalRequests}`);
  console.log(`Successful:         ${stats.successfulRequests}`);
  console.log(`Failed:             ${stats.failedRequests}`);
  console.log(`Success Rate:       ${((stats.successfulRequests / Math.max(1, stats.totalRequests)) * 100).toFixed(2)}%`);
  console.log(`Requests/sec:       ${rps.toFixed(2)}`);
  console.log('');
  console.log('Response Times (ms):');
  console.log(`  Min:  ${sorted[0] || 0}`);
  console.log(`  Avg:  ${(stats.responseTimes.reduce((a, b) => a + b, 0) / Math.max(1, stats.responseTimes.length)).toFixed(1)}`);
  console.log(`  P50:  ${pct(0.5)}`);
  console.log(`  P95:  ${pct(0.95)}`);
  console.log(`  P99:  ${pct(0.99)}`);
  console.log(`  Max:  ${sorted[sorted.length - 1] || 0}`);
  console.log('');
  console.log('Errors by Code:');
  const codes = Object.entries(stats.errorsByCode).sort((a, b) => a[1] - b[1]);
  for (const [code, count] of codes) console.log(`  ${code}: ${count}`);
  if (codes.length === 0) console.log('  (none)');
  console.log('');
  console.log('Endpoint Breakdown:');
  for (const [endpoint, data] of Object.entries(stats.endpoints)) {
    const avg = data.totalDuration / Math.max(1, data.count);
    const errRate = ((data.errors / data.count) * 100).toFixed(1);
    console.log(`  ${endpoint}: ${data.count} req, ${avg.toFixed(0)}ms avg, ${errRate}% errors`);
  }
  const fiveXx = Object.entries(stats.errorsByCode)
    .filter(([c]) => /^5/.test(c)).reduce((a, [, n]) => a + n, 0);
  console.log(`\n5xx count: ${fiveXx}`);
}

main().catch((err) => { console.error('Load test failed:', err.message); process.exit(1); });
