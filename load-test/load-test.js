const http = require('http');
const https = require('https');
const { URL } = require('url');

const BASE_URL = process.env.BASE_URL || 'http://localhost:8081/assessment/api';
const AI_URL = process.env.AI_URL || 'http://localhost:5000';
const CONCURRENT_USERS = parseInt(process.env.CONCURRENT_USERS || '50');
const DURATION_SECONDS = parseInt(process.env.DURATION_SECONDS || '120');
const RAMP_UP_SECONDS = parseInt(process.env.RAMP_UP_SECONDS || '30');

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

function httpRequest(method, path, body = null, headers = {}) {
  return new Promise((resolve, reject) => {
    const url = new URL(path, BASE_URL);
    const options = {
      hostname: url.hostname,
      port: url.port || 8081,
      path: url.pathname + url.search,
      method: method,
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        ...headers,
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

    req.on('error', (err) => {
      reject(err);
    });

    req.on('timeout', () => {
      req.destroy();
      reject(new Error('Request timeout'));
    });

    if (body) {
      req.write(JSON.stringify(body));
    }
    req.end();
  });
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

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

async function login(email, password) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/auth/login', { email, password });
    recordRequest('POST /auth/login', start, res.status);
    if (res.status === 200) {
      const data = JSON.parse(res.body);
      return data.token || data.accessToken || null;
    }
    return null;
  } catch (err) {
    recordRequest('POST /auth/login', start, 0, err.message);
    return null;
  }
}

async function startAssessment(token, assessmentId) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/assessments/${assessmentId}/start`, {}, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`POST /assessments/${assessmentId}/start`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`POST /assessments/${assessmentId}/start`, start, 0, err.message);
    return null;
  }
}

async function submitCode(token, assessmentId, questionId, sourceCode, language = 'java') {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/assessments/${assessmentId}/submit`, {
      questionId,
      sourceCode,
      language,
    }, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`POST /assessments/${assessmentId}/submit`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`POST /assessments/${assessmentId}/submit`, start, 0, err.message);
    return null;
  }
}

async function finishAssessment(token, assessmentId, userId) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/assessments/${assessmentId}/finish`, null, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`POST /assessments/${assessmentId}/finish`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`POST /assessments/${assessmentId}/finish`, start, 0, err.message);
    return null;
  }
}

async function getAssessment(token, assessmentId) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/assessments/${assessmentId}`, null, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`GET /assessments/${assessmentId}`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`GET /assessments/${assessmentId}`, start, 0, err.message);
    return null;
  }
}

async function getProctoringPolicy(token, assessmentId) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/assessments/${assessmentId}/proctoring-policy`, null, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`GET /assessments/${assessmentId}/proctoring-policy`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`GET /assessments/${assessmentId}/proctoring-policy`, start, 0, err.message);
    return null;
  }
}

async function getSessionStatus(token, sessionId) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET', `/proctoring/session/${sessionId}/status`, null, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`GET /proctoring/session/${sessionId}/status`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`GET /proctoring/session/${sessionId}/status`, start, 0, err.message);
    return null;
  }
}

async function heartbeat(token, sessionId) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', `/proctoring/session/${sessionId}/heartbeat`, {
      clientTimestamp: Date.now(),
      deviceState: 'active',
      networkState: 'connected',
    }, {
      'Authorization': `Bearer ${token}`,
    });
    recordRequest(`POST /proctoring/session/${sessionId}/heartbeat`, start, res.status);
    return res.status === 200 ? JSON.parse(res.body) : null;
  } catch (err) {
    recordRequest(`POST /proctoring/session/${sessionId}/heartbeat`, start, 0, err.message);
    return null;
  }
}

async function runLoadTest() {
  console.log(`\n=== Load Test Configuration ===`);
  console.log(`Base URL:          ${BASE_URL}`);
  console.log(`AI Engine URL:     ${AI_URL}`);
  console.log(`Concurrent Users:  ${CONCURRENT_USERS}`);
  console.log(`Duration:          ${DURATION_SECONDS}s`);
  console.log(`Ramp-Up:           ${RAMP_UP_SECONDS}s`);
  console.log(`==============================\n`);

  stats.startTime = Date.now();
  const endTime = stats.startTime + DURATION_SECONDS * 1000;
  const rampUpEnd = stats.startTime + RAMP_UP_SECONDS * 1000;

  const users = [];
  for (let i = 0; i < CONCURRENT_USERS; i++) {
    users.push({
      id: i + 1,
      email: `student${i + 1}@test.com`,
      password: 'Student123',
      token: null,
      userId: null,
      assessmentId: 1,
      sessionId: null,
      active: false,
      errors: 0,
      requestsMade: 0,
    });
  }

  let activeUsers = 0;
  const userPromises = [];

  for (const user of users) {
    const userPromise = (async () => {
      const userStart = Date.now();

      while (Date.now() < endTime) {
        const elapsed = (Date.now() - userStart) / 1000;

        if (elapsed < RAMP_UP_SECONDS && user.id > Math.floor((elapsed / RAMP_UP_SECONDS) * CONCURRENT_USERS)) {
          await sleep(100);
          continue;
        }

        try {
          if (!user.token) {
            const loginResult = await login(user.email, user.password);
            if (loginResult) {
              user.token = loginResult;
              user.active = true;
              activeUsers++;
            } else {
              user.errors++;
              await sleep(1000);
              continue;
            }
          }

          if (!user.token) {
            await sleep(1000);
            continue;
          }

          const assessment = await getAssessment(user.token, user.assessmentId);
          user.requestsMade++;

          if (assessment && !user.sessionId) {
            const startResult = await startAssessment(user.token, user.assessmentId);
            user.requestsMade++;
            if (startResult && startResult.sessionId) {
              user.sessionId = startResult.sessionId;
            }
          }

          if (user.sessionId) {
            const hbResult = await heartbeat(user.token, user.sessionId);
            user.requestsMade++;

            if (Math.random() < 0.1) {
              const policy = await getProctoringPolicy(user.token, user.assessmentId);
              user.requestsMade++;
            }

            if (Math.random() < 0.05) {
              const submitResult = await submitCode(
                user.token,
                user.assessmentId,
                `question-${Math.floor(Math.random() * 5) + 1}`,
                `public class Solution { public int solve(int a, int b) { return a + b; } }`,
                'java'
              );
              user.requestsMade++;
            }

            if (Math.random() < 0.02) {
              const finishResult = await finishAssessment(user.token, user.assessmentId, user.id);
              user.requestsMade++;
              if (finishResult) {
                user.sessionId = null;
                user.token = null;
                user.active = false;
                activeUsers--;
              }
            }
          }

          await sleep(500 + Math.random() * 1000);
        } catch (err) {
          user.errors++;
          await sleep(1000);
        }
      }
    })();

    userPromises.push(userPromise);

    if (Date.now() > rampUpEnd) break;
  }

  await Promise.all(userPromises);

  stats.endTime = Date.now();

  return stats;
}

function printReport(stats) {
  const duration = (stats.endTime - stats.startTime) / 1000;
  const rps = stats.totalRequests / duration;
  const sortedTimes = [...stats.responseTimes].sort((a, b) => a - b);
  const p50 = sortedTimes[Math.floor(sortedTimes.length * 0.5)] || 0;
  const p95 = sortedTimes[Math.floor(sortedTimes.length * 0.95)] || 0;
  const p99 = sortedTimes[Math.floor(sortedTimes.length * 0.99)] || 0;
  const avgTime = stats.responseTimes.reduce((a, b) => a + b, 0) / stats.responseTimes.length || 0;
  const minTime = sortedTimes[0] || 0;
  const maxTime = sortedTimes[sortedTimes.length - 1] || 0;

  console.log('\n=== Load Test Results ===');
  console.log(`Duration:          ${duration.toFixed(1)}s`);
  console.log(`Total Requests:    ${stats.totalRequests}`);
  console.log(`Successful:        ${stats.successfulRequests}`);
  console.log(`Failed:            ${stats.failedRequests}`);
  console.log(`Success Rate:      ${((stats.successfulRequests / stats.totalRequests) * 100).toFixed(2)}%`);
  console.log(`Requests/sec:      ${rps.toFixed(2)}`);
  console.log('');
  console.log('Response Times (ms):');
  console.log(`  Min:    ${minTime}`);
  console.log(`  Avg:    ${avgTime.toFixed(1)}`);
  console.log(`  P50:    ${p50}`);
  console.log(`  P95:    ${p95}`);
  console.log(`  P99:    ${p99}`);
  console.log(`  Max:    ${maxTime}`);
  console.log('');

  console.log('Errors by Code:');
  for (const [code, count] of Object.entries(stats.errorsByCode).sort()) {
    console.log(`  ${code}: ${count}`);
  }
  console.log('');

  console.log('Endpoint Breakdown:');
  for (const [endpoint, data] of Object.entries(stats.endpoints)) {
    const avg = data.totalDuration / data.count || 0;
    const errRate = (data.errors / data.count * 100).toFixed(1);
    console.log(`  ${endpoint}: ${data.count} req, ${avg.toFixed(0)}ms avg, ${errRate}% errors`);
  }
  console.log('');
}

async function main() {
  try {
    const stats = await runLoadTest();
    printReport(stats);

    const jsonStats = {
      ...stats,
      responseTimes: stats.responseTimes.slice(0, 1000),
      duration: (stats.endTime - stats.startTime) / 1000,
      rps: stats.totalRequests / ((stats.endTime - stats.startTime) / 1000),
      p50: [...stats.responseTimes].sort((a, b) => a - b)[Math.floor(stats.responseTimes.length * 0.5)] || 0,
      p95: [...stats.responseTimes].sort((a, b) => a - b)[Math.floor(stats.responseTimes.length * 0.95)] || 0,
      p99: [...stats.responseTimes].sort((a, b) => a - b)[Math.floor(stats.responseTimes.length * 0.99)] || 0,
    };
    console.log('\n=== JSON Results ===');
    console.log(JSON.stringify(jsonStats, null, 2));
  } catch (err) {
    console.error('Load test failed:', err.message);
    process.exit(1);
  }
}

main();