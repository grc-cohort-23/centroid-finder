import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';
import { EventEmitter } from 'events';

// Set up env before the first import of app.js
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-conc-test-videos-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-conc-test-jobs-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-conc-test-results-'));
process.env.VIDEOS_DIR = videosDir;
process.env.JOBS_DIR = jobsDir;
process.env.RESULTS_DIR = resultsDir;
delete process.env.SUPABASE_URL;
delete process.env.SUPABASE_SERVICE_ROLE_KEY;

const { createFileJobStore } = await import('../lib/jobStore.js');
const { createProcessRouter } = await import('../routes/process.js');
const { default: supertest } = await import('supertest');
import express from 'express';

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(jobsDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

/** A fake spawn that returns a controllable child process */
function makePausedSpawn() {
  const child = new EventEmitter();
  child.stderr = new EventEmitter();
  child.unref = () => {};
  child.finish = (code) => child.emit('exit', code);
  return child;
}

/** Builds an app with the process router wired to a fake spawn and a low cap */
function makeApp(store, { maxConcurrent = 1, spawnFn = controlledSpawn } = {}) {
  const app = express();
  app.use(express.json());
  // Minimal auth shim: req.user = null (guests)
  app.use((req, _res, next) => { req.user = null; next(); });
  app.use(createProcessRouter(store, { maxConcurrent, spawnFn }));
  return app;
}

// A fake spawnFn that wraps a child the test controls
let _fakeChild;
const controlledSpawn = (..._args) => {
  _fakeChild = makePausedSpawn();
  return _fakeChild;
};

/** Polls until `check` returns true, so tests do not depend on a fixed sleep. */
async function waitFor(check, timeoutMs = 2000) {
  const start = Date.now();
  while (!(await check())) {
    if (Date.now() - start > timeoutMs) throw new Error('waitFor timed out');
    await new Promise((resolve) => setTimeout(resolve, 10));
  }
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

test('POST /process returns 429 when the concurrent cap is reached', async () => {
  const store = createFileJobStore({ jobsDir });
  await writeFile(path.join(videosDir, 'cap.mp4'), 'fake');

  const app = makeApp(store, { maxConcurrent: 1 });

  // First request — job is running (child not finished)
  const res1 = await supertest(app)
    .post('/process/cap.mp4?targetColor=ff0000&threshold=50');
  assert.equal(res1.status, 202);

  // Second request while first is still running
  const res2 = await supertest(app)
    .post('/process/cap.mp4?targetColor=ff0000&threshold=50');
  assert.equal(res2.status, 429);
  assert.equal(res2.body.error, 'Too many jobs running, try again shortly');
});

test('POST /process does not save a job when the cap is hit', async () => {
  const store = createFileJobStore({ jobsDir });
  await writeFile(path.join(videosDir, 'cap2.mp4'), 'fake');
  const app = makeApp(store, { maxConcurrent: 1 });

  // Fill the slot
  await supertest(app).post('/process/cap2.mp4?targetColor=ff0000&threshold=50');
  // Try again at the limit
  const res = await supertest(app).post('/process/cap2.mp4?targetColor=ff0000&threshold=50');
  assert.equal(res.status, 429);
  // No jobId means no job was saved
  assert.equal('jobId' in res.body, false);
});

test('the slot opens again after a job exits', async () => {
  const store = createFileJobStore({ jobsDir });
  await writeFile(path.join(videosDir, 'recover.mp4'), 'fake');
  const app = makeApp(store, { maxConcurrent: 1 });

  const res1 = await supertest(app).post('/process/recover.mp4?targetColor=ff0000&threshold=50');
  assert.equal(res1.status, 202);
  const firstChild = _fakeChild;

  const full = await supertest(app).post('/process/recover.mp4?targetColor=ff0000&threshold=50');
  assert.equal(full.status, 429);

  // Exit code 1 with no CSV: the job is marked "error", which must free the slot.
  firstChild.finish(1);
  await waitFor(async () => (await store.getJob(res1.body.jobId)).status === 'error');

  const res3 = await supertest(app).post('/process/recover.mp4?targetColor=ff0000&threshold=50');
  assert.equal(res3.status, 202);
});

test('two jobs fit under a cap of 2 but a third gets 429', async () => {
  const store = createFileJobStore({ jobsDir });
  await writeFile(path.join(videosDir, 'two.mp4'), 'fake');
  const app = makeApp(store, { maxConcurrent: 2 });

  const r1 = await supertest(app).post('/process/two.mp4?targetColor=ff0000&threshold=50');
  const r2 = await supertest(app).post('/process/two.mp4?targetColor=ff0000&threshold=50');
  const r3 = await supertest(app).post('/process/two.mp4?targetColor=ff0000&threshold=50');

  assert.equal(r1.status, 202);
  assert.equal(r2.status, 202);
  assert.equal(r3.status, 429);
});

test('a failed job start gives its slot back instead of leaking it', async () => {
  const store = createFileJobStore({ jobsDir });
  await writeFile(path.join(videosDir, 'leak.mp4'), 'fake');
  let failNext = true;
  const flakyStore = {
    ...store,
    saveJob: async (job) => {
      if (failNext) {
        failNext = false;
        throw new Error('disk full');
      }
      return store.saveJob(job);
    },
  };
  const app = makeApp(flakyStore, { maxConcurrent: 1 });

  const failed = await supertest(app).post('/process/leak.mp4?targetColor=ff0000&threshold=50');
  assert.equal(failed.status, 500);

  // With the leak this would be 429 forever, because the cap is 1.
  const retry = await supertest(app).post('/process/leak.mp4?targetColor=ff0000&threshold=50');
  assert.equal(retry.status, 202);
});
