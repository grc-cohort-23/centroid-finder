import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

// Set up env before the first import of app.js
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-videos-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-jobs-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-results-'));
process.env.VIDEOS_DIR = videosDir;
process.env.JOBS_DIR = jobsDir;
process.env.RESULTS_DIR = resultsDir;
delete process.env.SUPABASE_URL;
delete process.env.SUPABASE_SERVICE_ROLE_KEY;

const { createApp } = await import('../app.js');
const { default: supertest } = await import('supertest');
const { createFileJobStore } = await import('../lib/jobStore.js');

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(jobsDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

const makeVerify = (user) => async () => user;

const BASE = '00000000-0000-4000-8000-00000000000';

async function seedJob(store, jobId, userId, createdAt) {
  await store.saveJob({
    jobId,
    status: 'done',
    video: 'clip.mp4',
    targetColor: 'ff0000',
    threshold: '50',
    userId,
    createdAt,
    result: `/results/${jobId}.csv`,
  });
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

test('GET /api/jobs returns 401 for a guest (no token)', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const res = await supertest(app).get('/api/jobs');
  assert.equal(res.status, 401);
  assert.equal(res.body.error, 'Sign in to see saved jobs');
});

test('GET /api/jobs returns 401 with the exact error message', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const res = await supertest(app).get('/api/jobs');
  assert.equal(res.body.error, 'Sign in to see saved jobs');
});

test('GET /api/jobs returns empty array when user has no jobs', async () => {
  const store = createFileJobStore({ jobsDir });
  const user = { id: 'user-no-jobs', email: 'x@test.com' };
  const app = createApp({ store, verifyToken: makeVerify(user) });

  const res = await supertest(app)
    .get('/api/jobs')
    .set('Authorization', 'Bearer validtoken');

  assert.equal(res.status, 200);
  assert.deepEqual(res.body, []);
});

test('GET /api/jobs returns the user\'s jobs newest first', async () => {
  const store = createFileJobStore({ jobsDir });
  const user = { id: 'user-with-jobs', email: 'y@test.com' };
  const app = createApp({ store, verifyToken: makeVerify(user) });

  const idA = `${BASE}A`;
  const idB = `${BASE}B`;
  await seedJob(store, idA, user.id, '2026-01-01T00:00:00.000Z');
  await seedJob(store, idB, user.id, '2026-01-01T00:01:00.000Z');

  const res = await supertest(app)
    .get('/api/jobs')
    .set('Authorization', 'Bearer validtoken');

  assert.equal(res.status, 200);
  const ids = res.body.map((j) => j.jobId);
  assert.ok(ids.indexOf(idB) < ids.indexOf(idA), 'newer job should come first');
});

test('GET /api/jobs user A cannot see user B\'s jobs', async () => {
  const store = createFileJobStore({ jobsDir });
  const userA = { id: 'user-a-isolation', email: 'a@test.com' };
  const userB = { id: 'user-b-isolation', email: 'b@test.com' };
  const app = createApp({ store, verifyToken: makeVerify(userA) });

  const idB = `${BASE}C`;
  await seedJob(store, idB, userB.id, '2026-01-01T00:02:00.000Z');

  const res = await supertest(app)
    .get('/api/jobs')
    .set('Authorization', 'Bearer validtoken');

  assert.equal(res.status, 200);
  const ids = res.body.map((j) => j.jobId);
  assert.equal(ids.includes(idB), false, 'user A must not see user B\'s job');
});

test('GET /api/jobs returns 200 with only the signed-in user\'s jobs', async () => {
  const store = createFileJobStore({ jobsDir });
  const userA = { id: 'user-a-own', email: 'a2@test.com' };
  const userB = { id: 'user-b-own', email: 'b2@test.com' };
  const app = createApp({ store, verifyToken: makeVerify(userA) });

  const idA = `${BASE}D`;
  const idB = `${BASE}E`;
  await seedJob(store, idA, userA.id, '2026-01-01T00:03:00.000Z');
  await seedJob(store, idB, userB.id, '2026-01-01T00:04:00.000Z');

  const res = await supertest(app)
    .get('/api/jobs')
    .set('Authorization', 'Bearer validtoken');

  assert.equal(res.status, 200);
  const ids = res.body.map((j) => j.jobId);
  assert.ok(ids.includes(idA), 'user A sees their own job');
  assert.equal(ids.includes(idB), false, 'user A does not see user B\'s job');
});
