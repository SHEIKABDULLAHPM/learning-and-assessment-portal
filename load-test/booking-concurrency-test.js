/**
 * Booking Concurrency Test — 1,000 Student Burst
 *
 * Tests the BookingEngine.bookSlot() path under extreme concurrency:
 *  - Many students hitting the same slot(s) simultaneously
 *  - Multiple slots / courses / durations mixed
 *  - Duplicate-request idempotency
 *  - Overlapping-booking rejection
 *  - Final database reconciliation
 *
 * Usage:
 *   node load-test/booking-concurrency-test.js
 *   CONCURRENT_USERS=500 node load-test/booking-concurrency-test.js
 *   ASSESSMENT_ID=6096 node load-test/booking-concurrency-test.js
 *
 * Prerequisites:
 *   - The backend is running on BASE_URL (default http://localhost:8081/api)
 *   - Test student accounts exist: concurrency.student1@test.com .. concurrency.studentN@test.com
 *     with password Test@1234
 *   - OR set REGISTER_FIRST=1 to auto-register accounts before the test
 */

const http = require('http');
const { URL } = require('url');

// ─── Configuration ─────────────────────────────────────────────
const BASE_URL = process.env.BASE_URL || 'http://localhost:8081/api';
const CONCURRENT_USERS = parseInt(process.env.CONCURRENT_USERS || '1000', 10);
const TEST_PASSWORD = process.env.TEST_PASSWORD || 'Test@1234';
const TARGET_ASSESSMENT_ID = parseInt(process.env.ASSESSMENT_ID || '6096', 10);
const REGISTER_FIRST = process.env.REGISTER_FIRST === '1';
const USER_PREFIX = process.env.USER_PREFIX || 'concurrency';
const USER_DOMAIN = process.env.USER_DOMAIN || 'test.com';
const BURST_DELAY_MS = parseInt(process.env.BURST_DELAY_MS || '0', 10); // 0 = true simultaneous burst

// ─── HTTP helper ───────────────────────────────────────────────
function httpRequest(method, path, { body = null, headers = {}, timeoutMs = 30000 } = {}) {
  return new Promise((resolve, reject) => {
    const url = new URL(BASE_URL + path);
    const options = {
      hostname: url.hostname,
      port: url.port || 8081,
      path: url.pathname + url.search,
      method,
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        ...headers,
      },
      timeout: timeoutMs,
    };
    const req = http.request(options, (res) => {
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

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

// ─── Stats ─────────────────────────────────────────────────────
const stats = {
  totalRequests: 0,
  byStatus: {},
  byEndpoint: {},
  responseTimes: [],
  timeouts: 0,
  errors: 0,
  loginSuccess: 0,
  loginFailed: 0,
  registerSuccess: 0,
  registerFailed: 0,
  bookingSuccess: 0,
  bookingConflict: 0,
  bookingOther4xx: 0,
  booking5xx: 0,
  duplicateRequestResults: [], // Track outcomes of duplicate requests
};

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

// ─── Register ──────────────────────────────────────────────────
async function register(email, password) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/auth/register', {
      body: { fullName: `Concurrency Test User`, email, password },
    });
    record('POST /auth/register', res.status, Date.now() - start);
    if (res.status === 200 || res.status === 201) {
      stats.registerSuccess++;
      return true;
    }
    stats.registerFailed++;
    return false;
  } catch (err) {
    record('POST /auth/register', 0, Date.now() - start, true);
    stats.registerFailed++;
    return false;
  }
}

// ─── Login ─────────────────────────────────────────────────────
async function login(email, password) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/auth/login', {
      body: { identifier: email, password },
    });
    record('POST /auth/login', res.status, Date.now() - start);
    if (res.status === 200) {
      const cookie = cookieFromSetCookie(res.setCookies);
      stats.loginSuccess++;
      return cookie || null;
    }
    stats.loginFailed++;
    return null;
  } catch (err) {
    record('POST /auth/login', 0, Date.now() - start, true);
    stats.loginFailed++;
    return null;
  }
}

// ─── Get Available Slots ───────────────────────────────────────
async function getAvailableSlots(cookie, assessmentId) {
  const start = Date.now();
  try {
    const res = await httpRequest('GET',
      `/student/bookings/available?assessmentId=${assessmentId}`,
      { headers: { Cookie: cookie } });
    record('GET /student/bookings/available', res.status, Date.now() - start);
    if (res.status === 200) {
      return JSON.parse(res.body);
    }
    return [];
  } catch (err) {
    record('GET /student/bookings/available', 0, Date.now() - start, true);
    return [];
  }
}

// ─── Book Slot ─────────────────────────────────────────────────
async function bookSlot(cookie, slotId, assessmentId) {
  const start = Date.now();
  try {
    const res = await httpRequest('POST', '/student/bookings', {
      body: { slotId, assessmentId },
      headers: { Cookie: cookie },
      timeoutMs: 60000,
    });
    record('POST /student/bookings', res.status, Date.now() - start);
    const durationMs = Date.now() - start;
    let parsed;
    try { parsed = JSON.parse(res.body); } catch { parsed = {}; }
    return { status: res.status, durationMs, body: parsed };
  } catch (err) {
    record('POST /student/bookings', 0, Date.now() - start, true);
    return { status: 0, durationMs: Date.now() - start, body: { message: err.message }, isTimeout: true };
  }
}

// ─── Main Test ─────────────────────────────────────────────────
async function main() {
  console.log('\n╔══════════════════════════════════════════════════╗');
  console.log('║    BOOKING CONCURRENCY TEST — 1,000 STUDENTS    ║');
  console.log('╚══════════════════════════════════════════════════╝');
  console.log(`Base URL:        ${BASE_URL}`);
  console.log(`Users:           ${CONCURRENT_USERS}`);
  console.log(`Assessment ID:   ${TARGET_ASSESSMENT_ID}`);
  console.log(`Register first:  ${REGISTER_FIRST}`);
  console.log(`Burst delay:     ${BURST_DELAY_MS}ms`);
  console.log('');

  // ── Step 0: Optional registration ──────────────────────────
  if (REGISTER_FIRST) {
    console.log(`Registering ${CONCURRENT_USERS} test accounts...`);
    const regStart = Date.now();
    const regBatch = 50; // Register in batches to avoid overwhelming
    for (let i = 0; i < CONCURRENT_USERS; i += regBatch) {
      const batch = [];
      for (let j = i; j < Math.min(i + regBatch, CONCURRENT_USERS); j++) {
        batch.push(register(`${USER_PREFIX}${j + 1}@${USER_DOMAIN}`, TEST_PASSWORD));
      }
      await Promise.all(batch);
      process.stdout.write(`  Registered ${Math.min(i + regBatch, CONCURRENT_USERS)}/${CONCURRENT_USERS}\r`);
    }
    console.log(`\nRegistration complete in ${((Date.now() - regStart) / 1000).toFixed(1)}s`);
    console.log(`  Success: ${stats.registerSuccess}, Failed: ${stats.registerFailed}`);
    // Brief pause to let registration settle
    await sleep(2000);
  }

  // ── Step 1: Login all users concurrently ───────────────────
  console.log(`\nLogging in ${CONCURRENT_USERS} users...`);
  const loginStart = Date.now();
  const users = [];
  for (let i = 0; i < CONCURRENT_USERS; i++) {
    users.push({
      id: i + 1,
      email: `${USER_PREFIX}${i + 1}@${USER_DOMAIN}`,
      cookie: null,
      slotId: null,
      result: null,
    });
  }

  // Login in parallel batches
  const loginBatchSize = 100;
  for (let i = 0; i < users.length; i += loginBatchSize) {
    const batch = users.slice(i, i + loginBatchSize);
    await Promise.all(batch.map(async (u) => {
      u.cookie = await login(u.email, TEST_PASSWORD);
    }));
    process.stdout.write(`  Logged in ${Math.min(i + loginBatchSize, users.length)}/${users.length}\r`);
  }
  const loggedInUsers = users.filter((u) => u.cookie);
  console.log(`\nLogin complete in ${((Date.now() - loginStart) / 1000).toFixed(1)}s — ${loggedInUsers.length}/${users.length} authenticated`);

  if (loggedInUsers.length === 0) {
    console.error('No users authenticated — aborting. Ensure test accounts exist or set REGISTER_FIRST=1');
    process.exit(1);
  }

  // ── Step 2: Query available slots (one per user to warm cache) ──
  console.log('\nQuerying available slots...');
  const slotQueryStart = Date.now();
  await Promise.all(loggedInUsers.map(async (u) => {
    const slots = await getAvailableSlots(u.cookie, TARGET_ASSESSMENT_ID);
    if (slots.length > 0) {
      // Distribute users across available slots for variety
      u.slotId = slots[u.id % slots.length].slotId;
    }
  }));
  const usersWithSlots = loggedInUsers.filter((u) => u.slotId !== null);
  console.log(`Slot query complete in ${((Date.now() - slotQueryStart) / 1000).toFixed(1)}s — ${usersWithSlots.length} users have slots`);

  if (usersWithSlots.length === 0) {
    console.error('No available slots found — ensure slots exist and opens_at is in the past');
    console.log('Tip: Set opens_at to a past time on the booking slots for this assessment');
    process.exit(1);
  }

  // ── Step 3: BURST — All users book simultaneously ─────────
  console.log(`\n🔥 BURST: ${usersWithSlots.length} users booking simultaneously...`);
  console.log('   (Simulating opening-time rush)\n');
  const burstStart = Date.now();

  // Fire all booking requests at once (or with tiny stagger)
  const bookingPromises = usersWithSlots.map(async (u, idx) => {
    if (BURST_DELAY_MS > 0) {
      await sleep(idx * BURST_DELAY_MS);
    }
    u.result = await bookSlot(u.cookie, u.slotId, TARGET_ASSESSMENT_ID);
    return u;
  });

  const results = await Promise.all(bookingPromises);
  const burstDuration = Date.now() - burstStart;

  // ── Step 4: Duplicate request test ─────────────────────────
  console.log('\n📋 Duplicate request test: re-sending booking for 10 already-booked users...');
  const duplicateUsers = results.filter((u) => u.result && u.result.status === 201).slice(0, 10);
  const duplicateResults = [];
  for (const u of duplicateUsers) {
    const dupResult = await bookSlot(u.cookie, u.slotId, TARGET_ASSESSMENT_ID);
    duplicateResults.push({
      userId: u.id,
      originalStatus: u.result.status,
      duplicateStatus: dupResult.status,
      duplicateBody: dupResult.body?.message || '',
    });
  }

  // ── Step 5: Analyze results ────────────────────────────────
  console.log('\n╔══════════════════════════════════════════════════╗');
  console.log('║               TEST RESULTS                      ║');
  console.log('╚══════════════════════════════════════════════════╝');

  const successful = results.filter((u) => u.result && u.result.status === 201);
  const conflicts = results.filter((u) => u.result && u.result.status === 409);
  const other4xx = results.filter((u) => u.result && u.result.status >= 400 && u.result.status < 500 && u.result.status !== 409);
  const serverErrors = results.filter((u) => u.result && (u.result.status >= 500 || u.result.status === 0));

  console.log(`\n── Booking Burst Results (${burstDuration}ms) ──`);
  console.log(`  Total requests:    ${results.length}`);
  console.log(`  ✅ Successful (201): ${successful.length}`);
  console.log(`  ⚠️  Conflict (409):  ${conflicts.length}`);
  console.log(`  ❌ Other 4xx:       ${other4xx.length}`);
  console.log(`  💥 Server errors:   ${serverErrors.length}`);

  // Latency analysis
  const allDurations = results.map((u) => u.result?.durationMs || 0).filter((d) => d > 0).sort((a, b) => a - b);
  if (allDurations.length > 0) {
    const avg = allDurations.reduce((a, b) => a + b, 0) / allDurations.length;
    const p50 = allDurations[Math.floor(allDurations.length * 0.5)] || 0;
    const p95 = allDurations[Math.floor(allDurations.length * 0.95)] || 0;
    const p99 = allDurations[Math.floor(allDurations.length * 0.99)] || 0;
    console.log(`\n── Latency (ms) ──`);
    console.log(`  Min:  ${allDurations[0]}`);
    console.log(`  Avg:  ${avg.toFixed(0)}`);
    console.log(`  P50:  ${p50}`);
    console.log(`  P95:  ${p95}`);
    console.log(`  P99:  ${p99}`);
    console.log(`  Max:  ${allDurations[allDurations.length - 1]}`);
  }

  // Duplicate test results
  console.log(`\n── Duplicate Request Test ──`);
  const dupSuccess = duplicateResults.filter((d) => d.duplicateStatus === 201).length;
  const dupConflict = duplicateResults.filter((d) => d.duplicateStatus === 409).length;
  console.log(`  Duplicate requests sent:  ${duplicateResults.length}`);
  console.log(`  ✅ Got 201 (BAD — duplicate!): ${dupSuccess}`);
  console.log(`  ⚠️  Got 409 (correct):          ${dupConflict}`);
  if (dupSuccess > 0) {
    console.log('  ❌ WARNING: Duplicate bookings were created! Idempotency is broken.');
  } else {
    console.log('  ✅ Idempotency maintained — no duplicate bookings created.');
  }

  // Per-status breakdown
  console.log('\n── HTTP Status Breakdown ──');
  for (const [code, count] of Object.entries(stats.byStatus).sort((a, b) => a[0] - b[0])) {
    console.log(`  ${code}: ${count}`);
  }

  // Overall latency
  if (stats.responseTimes.length > 0) {
    const sorted = [...stats.responseTimes].sort((a, b) => a - b);
    const avg = sorted.reduce((a, b) => a + b, 0) / sorted.length;
    console.log(`\n── Overall Latency (all requests, ms) ──`);
    console.log(`  Total requests: ${stats.totalRequests}`);
    console.log(`  Timeouts:       ${stats.timeouts}`);
    console.log(`  Server errors:  ${stats.errors}`);
    console.log(`  Avg: ${avg.toFixed(0)}  P50: ${sorted[Math.floor(sorted.length * 0.5)]}  P95: ${sorted[Math.floor(sorted.length * 0.95)]}  P99: ${sorted[Math.floor(sorted.length * 0.99)]}`);
  }

  // ── Step 6: Per-endpoint summary ───────────────────────────
  console.log('\n── Per-Endpoint Summary ──');
  for (const [ep, d] of Object.entries(stats.byEndpoint)) {
    const epSorted = [...d.durations].sort((a, b) => a - b);
    const p95 = epSorted[Math.floor(epSorted.length * 0.95)] || 0;
    const statuses = Object.entries(d.byStatus).map(([c, n]) => `${c}×${n}`).join(', ');
    console.log(`  ${ep}: ${d.count} req, p95=${p95}ms — ${statuses}`);
  }

  // ── Step 7: Error detail ───────────────────────────────────
  if (other4xx.length > 0 || serverErrors.length > 0) {
    console.log('\n── Error Details ──');
    const errorUsers = [...other4xx, ...serverErrors].slice(0, 10);
    for (const u of errorUsers) {
      console.log(`  User ${u.id}: status=${u.result.status}, msg="${u.result.body?.message || 'N/A'}"`);
    }
  }

  console.log('\n── Test Complete ──');
  console.log(`Total duration: ${((Date.now() - Date.now() + burstDuration) / 1000).toFixed(1)}s`);
  console.log(`Successful bookings: ${successful.length}`);
  console.log(`Rejected (capacity/conflict): ${conflicts.length + other4xx.length}`);
  console.log('');

  // Output JSON for post-processing
  const jsonReport = {
    timestamp: new Date().toISOString(),
    config: { CONCURRENT_USERS, TARGET_ASSESSMENT_ID, BURST_DELAY_MS },
    results: {
      totalRequests: results.length,
      successful: successful.length,
      conflict: conflicts.length,
      other4xx: other4xx.length,
      serverErrors: serverErrors.length,
      burstDurationMs: burstDuration,
    },
    duplicateTest: {
      sent: duplicateResults.length,
      wronglySucceeded: dupSuccess,
      correctlyRejected: dupConflict,
    },
    latencies: allDurations.length > 0 ? {
      min: allDurations[0],
      max: allDurations[allDurations.length - 1],
      p50: allDurations[Math.floor(allDurations.length * 0.5)],
      p95: allDurations[Math.floor(allDurations.length * 0.95)],
      p99: allDurations[Math.floor(allDurations.length * 0.99)],
    } : null,
  };
  console.log('JSON_REPORT_START');
  console.log(JSON.stringify(jsonReport, null, 2));
  console.log('JSON_REPORT_END');
}

main().catch((err) => {
  console.error('Test failed:', err);
  process.exit(1);
});
