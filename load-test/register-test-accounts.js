/**
 * Register test accounts for the booking concurrency test.
 *
 * Usage:
 *   node load-test/register-test-accounts.js
 *   CONCURRENT_USERS=200 node load-test/register-test-accounts.js
 */

const http = require('http');
const { URL } = require('url');

const BASE_URL = process.env.BASE_URL || 'http://localhost:8081/api';
const CONCURRENT_USERS = parseInt(process.env.CONCURRENT_USERS || '1000', 10);
const TEST_PASSWORD = process.env.TEST_PASSWORD || 'Test@1234';
const USER_PREFIX = process.env.USER_PREFIX || 'concurrency';
const USER_DOMAIN = process.env.USER_DOMAIN || 'test.com';

function httpRequest(method, path, { body = null, headers = {} } = {}) {
  return new Promise((resolve, reject) => {
    const url = new URL(BASE_URL + path);
    const options = {
      hostname: url.hostname,
      port: url.port || 8081,
      path: url.pathname + url.search,
      method,
      headers: { 'Content-Type': 'application/json', 'Accept': 'application/json', ...headers },
      timeout: 30000,
    };
    const req = http.request(options, (res) => {
      let data = '';
      res.on('data', (c) => { data += c; });
      res.on('end', () => resolve({ status: res.statusCode, body: data }));
    });
    req.on('timeout', () => { req.destroy(); reject(new Error('timeout')); });
    req.on('error', (err) => reject(err));
    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

async function register(email, password) {
  try {
    const res = await httpRequest('POST', '/auth/register', {
      body: { fullName: `Concurrency Test ${email.split('@')[0]}`, email, password },
    });
    return { email, status: res.status, success: res.status === 200 || res.status === 201 };
  } catch (err) {
    return { email, status: 0, success: false, error: err.message };
  }
}

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

async function main() {
  console.log(`Registering ${CONCURRENT_USERS} test accounts...`);
  const start = Date.now();
  let success = 0, failed = 0, skipped = 0;

  // Register in small batches to avoid overwhelming the server
  const batchSize = 20;
  for (let i = 0; i < CONCURRENT_USERS; i += batchSize) {
    const batch = [];
    for (let j = i; j < Math.min(i + batchSize, CONCURRENT_USERS); j++) {
      batch.push(register(`${USER_PREFIX}${j + 1}@${USER_DOMAIN}`, TEST_PASSWORD));
    }
    const results = await Promise.all(batch);
    for (const r of results) {
      if (r.success) success++;
      else if (r.status === 409) skipped++; // Already exists
      else failed++;
    }
    process.stdout.write(`  ${Math.min(i + batchSize, CONCURRENT_USERS)}/${CONCURRENT_USERS} (${success} ok, ${skipped} exists, ${failed} fail)\r`);
    // Small delay between batches to avoid rate limiting
    if (i + batchSize < CONCURRENT_USERS) await sleep(100);
  }

  const elapsed = ((Date.now() - start) / 1000).toFixed(1);
  console.log(`\n\nDone in ${elapsed}s`);
  console.log(`  Registered: ${success}`);
  console.log(`  Already existed: ${skipped}`);
  console.log(`  Failed: ${failed}`);
}

main().catch((err) => { console.error('Failed:', err); process.exit(1); });
