import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

// Set up env before the first import of app.js
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-videos-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-jobs-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-jobs-test-results-'));
process.env.VIDEOS_DIR = videosDir;
process.env.JOBS_DIR = jobsDir;
process.env.RESULTS_DIR = resultsDir;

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

const BASE = '00000000-0000-4000-8000-00000000000';
const SESSION_A = '11111111-1111-4111-8111-111111111111';
const SESSION_B = '22222222-2222-4222-8222-222222222222';

/** Saves a finished job that belongs to the given session. */
async function seedJob(store, jobId, sessionId, createdAt) {
  await store.saveJob({
    jobId,
    status: 'done',
    filename: 'clip.mp4',
    targetColor: 'ff0000',
    threshold: '50',
    sessionId,
    createdAt,
    result: `/results/${jobId}.csv`,
  });
}

/** Calls GET /api/jobs as the browser that holds the given sid cookie. */
function getJobsAs(app, sessionId) {
  return supertest(app).get('/api/jobs').set('Cookie', `sid=${sessionId}`);
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

test('GET /api/jobs gives a new visitor 200, an empty list and a sid cookie', async () => {
  const app = createApp({ store: createFileJobStore({ jobsDir }) });
  const res = await supertest(app).get('/api/jobs');
  assert.equal(res.status, 200);
  assert.deepEqual(res.body, []);
  const cookie = res.headers['set-cookie']?.[0] ?? '';
  assert.match(cookie, /^sid=[0-9a-f-]{36}/);
  assert.match(cookie, /HttpOnly/);
  assert.match(cookie, /SameSite=Lax/);
});

test("GET /api/jobs returns the session's jobs newest first", async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const idA = `${BASE}A`;
  const idB = `${BASE}B`;
  await seedJob(store, idA, SESSION_A, '2026-01-01T00:00:00.000Z');
  await seedJob(store, idB, SESSION_A, '2026-01-01T00:01:00.000Z');

  const res = await getJobsAs(app, SESSION_A);
  assert.equal(res.status, 200);
  const ids = res.body.map((j) => j.jobId);
  assert.ok(ids.indexOf(idB) < ids.indexOf(idA), 'newer job should come first');
});

test("GET /api/jobs does not show another session's jobs", async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const idB = `${BASE}C`;
  await seedJob(store, idB, SESSION_B, '2026-01-01T00:02:00.000Z');

  const res = await getJobsAs(app, SESSION_A);
  assert.equal(res.status, 200);
  assert.equal(res.body.map((j) => j.jobId).includes(idB), false);
});

test("GET /api/jobs shows only the caller's own jobs when both sessions have some", async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const idA = `${BASE}D`;
  const idB = `${BASE}E`;
  await seedJob(store, idA, SESSION_A, '2026-01-01T00:03:00.000Z');
  await seedJob(store, idB, SESSION_B, '2026-01-01T00:04:00.000Z');

  const ids = (await getJobsAs(app, SESSION_A)).body.map((j) => j.jobId);
  assert.ok(ids.includes(idA));
  assert.equal(ids.includes(idB), false);
});

test('GET /api/jobs returns jobs with a filename field, not video', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const id = `${BASE}G`;
  await seedJob(store, id, SESSION_A, '2026-01-01T00:06:00.000Z');

  const res = await getJobsAs(app, SESSION_A);
  assert.equal(res.status, 200);
  const job = res.body.find((j) => j.jobId === id);
  assert.ok(job, 'job should be in the response');
  assert.equal(job.filename, 'clip.mp4', 'filename field must be present');
  assert.equal(job.video, undefined, 'video field must not be present');
});


test('GET /api/jobs ignores old jobs saved without a sessionId', async () => {
  const store = createFileJobStore({ jobsDir });
  const app = createApp({ store });
  const idOld = `${BASE}F`;
  await seedJob(store, idOld, undefined, '2026-01-01T00:05:00.000Z');

  const ids = (await getJobsAs(app, SESSION_A)).body.map((j) => j.jobId);
  assert.equal(ids.includes(idOld), false);
});
