/**
 * Concurrency probe for the live stack (cookie-auth aware).
 *
 * The original load-test.js predates cookie-based auth and several endpoint
 * renames, so it can never authenticate or hit real routes against the current
 * backend. This probe logs in with the HttpOnly access_token cookie (exactly
 * like the SPA), then hammers the real student read paths and the session-start
 * path with N concurrent worker loops drawn from a pool of M users.
 *
 * Usage (from repo root):
 *   node load-test/concurrency-probe.js                 # 100 loops, 100 users, 60s
 *   CONCURRENT_LOOPS=300 USERS=100 DURATION_SECONDS=90 node load-test/concurrency-probe.js
 */
const http = require('http');
const https = require('https');
const { URL } = require('url');

const BASE_URL = process.env.BASE_URL || 'http://localhost:8081/api';
const CONCURRENT_LOOPS = parseInt(process.env.CONCURRENT_LOOPS || '100', 10);
const USERS = parseInt(process.env.USERS || '100', 10);
const DURATION_SECONDS = parseInt(process.env.DURATION_SECONDS || '60', 10);
const USER_START = parseInt(process.env.USER_START || '1', 10);

const DESKTOP_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36';

const stats = {
  totalRequests: 0,
  byStatus: {},
  byEndpoint: {},
  responseTimes: [],
  timeouts: 0,
  errors: 0,
};

function httpRequest(method, path, { body = null, headers = {} } = {}) {
  return new Promise((resolve, reject) => {
    // String-concatenate (NOT URL resolution) so absolute paths like /auth/login
    // keep the base's /api prefix.
    const url = new URL(BASE_URL + path);
    const options = {
      hostname: url.hostname,
      port: url.port || 8081,
      path: url.pathname + url.search,
      method,
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        'User-Agent': DESKTOP_UA,
        ...headers,
      },
      timeout: 30000,
    };
    const req = (url.protocol === 'https:' ? https : http).request(options, (res) => {
      let data = '';
      res.on('data', (c) => { data += c; });
      res.on('end', () => {
        const setCookies = res.headers['set-cookie'] || [];
        resolve({ status: res.statusCode, body: data, setCookies });
      });
    });
    req.on('timeout', () => { req.destroy(); reject(new Error('timeout')); });
    req.on('error', (err) => reject(err));
    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

/** Extract name=value pairs (access_token/refresh_token) from Set-Cookie headers. */
function cookieFromSetCookie(setCookies) {
  const pairs = [];
  for (const sc of setCookies || []) {
    const first = sc.split(';')[0].trim();
    if (first && !pairs.some((p) => p.startsWith(first.split('=')[0]))) {
      pairs.push(first);
    }
  }
  return pairs.join('; ');
}

function record(endpoint, status, durationMs, isTimeout = false) {
  stats.totalRequests++;
  stats.responseTimes.push(durationMs);
  stats.byStatus[status] = (stats.byStatus[status] || 0) + 1;
  if (!stats.byEndpoint[endpoint]) {
    stats.byEndpoint[endpoint] = { count: 0, byStatus: {}, durations: [] };
  }
  const ep = stats.byEndpoint[endpoint];
  ep.count++;
  ep.byStatus[status] = (ep.byStatus[status] || 0) + 1;
  ep.durations.push(durationMs);
  if (isTimeout) stats.timeouts++;
  if (status >= 500 || isTimeout) stats.errors++;
}

async function login(email, password) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/auth/login', {
      body: { email, password },
    });
    record('POST /auth/login', res.status, Date.now() - start);
    if (res.status === 200) {
      const cookie = cookieFromSetCookie(res.setCookies);
      if (cookie) return cookie;
      // Fall back to Bearer if a body token ever returns.
      try {
        const data = JSON.parse(res.body);
        if (data.token || data.accessToken) return null; // Bearer not supported here
      } catch { /* ignore */ }
    }
    return null;
  } catch (err) {
    record('POST /auth/login', 0, Date.now() - start, true);
    return null;
  }
}

async function main() {
  console.log('\n=== Concurrency Probe ===');
  console.log(`Base URL:         ${BASE_URL}`);
  console.log(`Concurrent loops: ${CONCURRENT_LOOPS}`);
  console.log(`User pool:        ${USERS} (student${USER_START}..student${USER_START + USERS - 1}@test.com)`);
  console.log(`Duration:         ${DURATION_SECONDS}s`);
  console.log('=============================\n');

  const users = [];
  for (let i = 0; i < USERS; i++) {
    users.push({ id: USER_START + i, cookie: null });
  }

  // Login once per user (concurrent — the realistic login burst).
  const loginStart = Date.now();
  await Promise.all(
    users.map(async (u) => {
      u.cookie = await login(`student${u.id}@test.com`, 'Student123');
    }),
  );
  const loginOk = users.filter((u) => u.cookie).length;
  console.log(`Login: ${loginOk}/${users.length} authenticated in ${((Date.now() - loginStart) / 1000).toFixed(1)}s`);
  if (loginOk === 0) {
    console.error('No users could authenticate — aborting.');
    process.exit(1);
  }

  // Exercise the session-start path once per user (403 without a today slot is
  // expected gating — we record it, not count it as a capacity failure).
  console.log('Probing POST /proctoring/sessions/start once per user...');
  await Promise.all(
    users.filter((u) => u.cookie).map(async (u) => {
      const start = Date.now();
      try {
        const res = await httpRequest('POST', '/proctoring/sessions/start', {
          body: { assessmentId: 1, studentId: u.id, webcamReady: false, screenReady: false },
          headers: { Cookie: u.cookie },
        });
        record('POST /proctoring/sessions/start', res.status, Date.now() - start);
      } catch (err) {
        record('POST /proctoring/sessions/start', 0, Date.now() - start, true);
      }
    }),
  );

  const startTime = Date.now();
  const endTime = startTime + DURATION_SECONDS * 1000;
  const loops = [];
  for (let l = 0; l < CONCURRENT_LOOPS; l++) {
    loops.push(
      (async () => {
        while (Date.now() < endTime) {
          const u = users[l % users.length];
          if (!u.cookie) { await sleep(200); continue; }
          for (const [label, method, path] of [
            ['GET /assessments/1', 'GET', '/assessments/1'],
            ['GET /assessments/1/slot-schedule', 'GET', '/assessments/1/slot-schedule'],
            ['GET /assessments/my-slots', 'GET', '/assessments/my-slots'],
          ]) {
            const s = Date.now();
            try {
              const res = await httpRequest(method, path, { headers: { Cookie: u.cookie } });
              record(label, res.status, Date.now() - s);
            } catch (err) {
              record(label, 0, Date.now() - s, true);
            }
          }
          await sleep(300 + Math.random() * 600);
        }
      })(),
    );
  }
  await Promise.all(loops);

  const duration = (Date.now() - startTime) / 1000;
  const sorted = [...stats.responseTimes].sort((a, b) => a - b);
  const pct = (p) => sorted[Math.floor(sorted.length * p)] || 0;
  const avg = sorted.reduce((a, b) => a + b, 0) / (sorted.length || 1);

  console.log('\n=== Results ===');
  console.log(`Duration:      ${duration.toFixed(1)}s`);
  console.log(`Total requests ${stats.totalRequests} (${(stats.totalRequests / duration).toFixed(1)}/s)`);
  console.log(`2xx/3xx:       ${stats.totalRequests - stats.errors}`);
  console.log(`5xx/timeouts:  ${stats.errors} (${((stats.errors / stats.totalRequests) * 100).toFixed(2)}%)`);
  console.log(`Latency ms: min=${sorted[0] || 0} avg=${avg.toFixed(1)} p50=${pct(0.5)} p95=${pct(0.95)} p99=${pct(0.99)} max=${sorted[sorted.length - 1] || 0}`);
  console.log('\nStatus histogram:');
  for (const [code, count] of Object.entries(stats.byStatus).sort((a, b) => a[0] - b[0])) {
    console.log(`  ${code}: ${count}`);
  }
  console.log('\nPer endpoint:');
  for (const [ep, d] of Object.entries(stats.byEndpoint)) {
    const epSorted = [...d.durations].sort((a, b) => a - b);
    const epP95 = epSorted[Math.floor(epSorted.length * 0.95)] || 0;
    const statuses = Object.entries(d.byStatus).map(([c, n]) => `${c}x${n}`).join(', ');
    console.log(`  ${ep}: ${d.count} req, p95=${epP95}ms — ${statuses}`);
  }
  console.log('');
}

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

main().catch((err) => { console.error('Probe failed:', err); process.exit(1); });
