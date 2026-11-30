import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

// Set up env before the first import of app.js so config.js reads the right dirs
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-auth-test-videos-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-auth-test-jobs-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-auth-test-results-'));
process.env.VIDEOS_DIR = videosDir;
process.env.JOBS_DIR = jobsDir;
process.env.RESULTS_DIR = resultsDir;
// No SUPABASE_URL — file store is used
delete process.env.SUPABASE_URL;
delete process.env.SUPABASE_SERVICE_ROLE_KEY;

const { createApp } = await import('../app.js');
const { default: supertest } = await import('supertest');
const { createOptionalAuth } = await import('../lib/auth.js');

import { after } from 'node:test';

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(jobsDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

// ---------------------------------------------------------------------------
// createOptionalAuth middleware directly
// ---------------------------------------------------------------------------

/** Builds a minimal Express-like request object */
function makeReq(headers = {}) {
  return { headers, user: undefined };
}

function makeRes() {
  const res = { _status: 200, _body: null };
  res.status = (n) => { res._status = n; return res; };
  res.json = (body) => { res._body = body; };
  return res;
}

test('no Authorization header sets req.user to null and calls next', async () => {
  const mw = createOptionalAuth({ verifyToken: async () => { throw new Error('called'); } });
  const req = makeReq();
  const res = makeRes();
  let nextCalled = false;
  await mw(req, res, () => { nextCalled = true; });
  assert.equal(req.user, null);
  assert.ok(nextCalled);
});

test('valid Bearer token sets req.user and calls next', async () => {
  const user = { id: 'user-1', email: 'a@b.com' };
  const mw = createOptionalAuth({ verifyToken: async () => user });
  const req = makeReq({ authorization: 'Bearer goodtoken' });
  const res = makeRes();
  let nextCalled = false;
  await mw(req, res, () => { nextCalled = true; });
  assert.deepEqual(req.user, user);
  assert.ok(nextCalled);
});

test('invalid token returns 401 with the exact error message', async () => {
  const mw = createOptionalAuth({ verifyToken: async () => { throw new Error('expired'); } });
  const req = makeReq({ authorization: 'Bearer badtoken' });
  const res = makeRes();
  await mw(req, res, () => { assert.fail('next should not be called'); });
  assert.equal(res._status, 401);
  assert.equal(res._body.error, 'Invalid or expired sign-in');
});

test('malformed Authorization header (no Bearer) returns 401', async () => {
  const mw = createOptionalAuth({ verifyToken: async () => ({}) });
  const req = makeReq({ authorization: 'Basic abc123' });
  const res = makeRes();
  await mw(req, res, () => { assert.fail('next should not be called'); });
  assert.equal(res._status, 401);
  assert.equal(res._body.error, 'Invalid or expired sign-in');
});

// ---------------------------------------------------------------------------
// Integration: POST /process saves the signed-in user's id
// ---------------------------------------------------------------------------

const { createFileJobStore } = await import('../lib/jobStore.js');

test('POST /process with a valid token saves the user id on the job', async () => {
  const store = createFileJobStore({ jobsDir });
  const user = { id: 'user-signed-in', email: 'x@example.com' };
  const app = createApp({ store, verifyToken: async () => user });
  const request = supertest(app);

  // POST /process requires the video to exist; use a plain file as a stand-in
  const { writeFile } = await import('fs/promises');
  await writeFile(path.join(videosDir, 'test.mp4'), 'fake');

  const res = await request
    .post('/process/test.mp4?targetColor=ff0000&threshold=50')
    .set('Authorization', 'Bearer validtoken');

  assert.equal(res.status, 202);
  const { jobId } = res.body;
  const job = await store.getJob(jobId);
  assert.equal(job.userId, 'user-signed-in');
});

test('POST /process without a token saves null as the user id', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const request = supertest(app);

  const { writeFile } = await import('fs/promises');
  await writeFile(path.join(videosDir, 'guest.mp4'), 'fake');

  const res = await request
    .post('/process/guest.mp4?targetColor=ff0000&threshold=50');

  assert.equal(res.status, 202);
  const { jobId } = res.body;
  const job = await store.getJob(jobId);
  assert.equal(job.userId, null);
});

test('POST /process with an invalid token returns 401', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({
    store,
    verifyToken: async () => { throw new Error('expired'); },
  });
  const request = supertest(app);

  const res = await request
    .post('/process/test.mp4?targetColor=ff0000&threshold=50')
    .set('Authorization', 'Bearer expiredtoken');

  assert.equal(res.status, 401);
  assert.equal(res.body.error, 'Invalid or expired sign-in');
});
