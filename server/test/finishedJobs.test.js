// Route tests for POST /api/jobs/finished: a job that the browser finished and uploads as files.
// No processor and no real job store are involved.

import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile, readFile, readdir } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-fin-videos-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-fin-results-'));
await writeFile(path.join(videosDir, 'clip.mp4'), '');
// Set before the app modules load so config.js picks them up.
process.env.VIDEOS_DIR = videosDir;
process.env.RESULTS_DIR = resultsDir;

const { default: express } = await import('express');
const { default: supertest } = await import('supertest');
const { createFinishedJobsRouter } = await import('../routes/finishedJobs.js');
const { createApp } = await import('../app.js');
const { TRACKS_HEADER } = await import('../lib/finishedJob.js');

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

const TRACKS = `${TRACKS_HEADER}\n0.00,0,1,face,0.91,412,288,360,250,104,76\n0.10,1,1,face,0.90,418,289,366,251,104,76\n`;
const SUMMARY = {
  version: 1,
  mode: 'faces',
  video: { width: 1280, height: 720, duration: 20.0 },
  sampling: { fps: 10, frames_sampled: 200 },
  tracks: [{ id: 1, label: 'face', first_seen: 0.0, last_seen: 0.1, frames: 2, avg_confidence: 0.905 }],
  counts: { face: 1 },
  backend: 'webgpu',
  annotated_video: null,
};

/** An app with the router, an in-memory store, and the `modes` flag on unless told otherwise. */
function makeApp({ modesFlag = true, failSave = false } = {}) {
  const jobs = new Map();
  const store = {
    saveJob: async (job) => {
      if (failSave) throw new Error('disk full');
      jobs.set(job.jobId, job);
    },
  };
  const app = express();
  app.use(createFinishedJobsRouter(store, { isEnabledFn: () => modesFlag }));
  return { app, jobs };
}

/** Builds the multipart request; each argument can be replaced or set to null to leave it out. */
function post(app, { filename = 'clip.mp4', mode = 'faces', tracks = TRACKS, summary = JSON.stringify(SUMMARY) } = {}) {
  const req = supertest(app).post('/api/jobs/finished');
  if (filename !== null) req.field('filename', filename);
  if (mode !== null) req.field('mode', mode);
  if (tracks !== null) req.attach('tracks', Buffer.from(tracks), 'tracks.csv');
  if (summary !== null) req.attach('summary', Buffer.from(summary), 'summary.json');
  return req;
}

test('a valid upload saves both files under a new job id and a job that is already done', async () => {
  const { app, jobs } = makeApp();

  const res = await post(app);

  assert.equal(res.status, 201);
  const { jobId, status, result } = res.body;
  assert.match(jobId, /^[0-9a-f-]{36}$/);
  assert.equal(status, 'done');
  assert.deepEqual(result, {
    tracks: `/results/${jobId}.tracks.csv`,
    summary: `/results/${jobId}.summary.json`,
    annotated: null,
  });
  assert.equal(await readFile(path.join(resultsDir, `${jobId}.tracks.csv`), 'utf8'), TRACKS);
  assert.deepEqual(JSON.parse(await readFile(path.join(resultsDir, `${jobId}.summary.json`), 'utf8')), SUMMARY);
  const job = jobs.get(jobId);
  assert.equal(job.status, 'done');
  assert.equal(job.mode, 'faces');
  assert.equal(job.filename, 'clip.mp4');
  assert.equal(job.source, 'browser');
  assert.deepEqual(job.result, result);
});

test('the route is hidden (404) while the modes flag is off, and the real app has it off by default', async () => {
  const { app } = makeApp({ modesFlag: false });
  const hidden = await post(app);
  assert.equal(hidden.status, 404);

  // createApp reads FEATURES from the environment; the test run has no `modes` flag.
  const real = await supertest(createApp({ store: { saveJob: async () => {} } }))
    .post('/api/jobs/finished').field('filename', 'clip.mp4');
  assert.equal(real.status, 404);
});

test('a missing or unsafe filename, an unknown mode and a missing file are 400s', async () => {
  const { app } = makeApp();
  assert.equal((await post(app, { filename: null })).status, 400);
  assert.equal((await post(app, { filename: '../etc/passwd' })).status, 400);
  assert.equal((await post(app, { mode: 'dragons' })).status, 400);
  assert.equal((await post(app, { mode: null })).status, 400);
  assert.equal((await post(app, { tracks: null })).status, 400);
  assert.equal((await post(app, { summary: null })).status, 400);
});

test('a video that is not in the videos folder is a 404', async () => {
  const { app } = makeApp();
  const res = await post(app, { filename: 'missing.mp4' });
  assert.equal(res.status, 404);
  assert.equal(res.body.error, 'Video not found');
});

test('invalid file content is a 400 that says what is wrong, and writes nothing', async () => {
  const before = (await readdir(resultsDir)).length;
  const { app, jobs } = makeApp();

  const badCsv = await post(app, { tracks: 'timestamp,x,y\n0.00,1,2\n' });
  assert.equal(badCsv.status, 400);
  assert.match(badCsv.body.error, /header/);

  const badJson = await post(app, { summary: '{' });
  assert.equal(badJson.status, 400);
  assert.match(badJson.body.error, /JSON/);

  const wrongMode = await post(app, { summary: JSON.stringify({ ...SUMMARY, mode: 'motion' }) });
  assert.equal(wrongMode.status, 400);
  assert.match(wrongMode.body.error, /mode/);

  const mismatch = await post(app, { summary: JSON.stringify({ ...SUMMARY, tracks: [{ ...SUMMARY.tracks[0], frames: 9 }] }) });
  assert.equal(mismatch.status, 400);
  assert.match(mismatch.body.error, /frames/);

  assert.equal(jobs.size, 0);
  assert.equal((await readdir(resultsDir)).length, before);
});

test('a header-only CSV with an empty summary is a valid job that found nothing', async () => {
  const { app } = makeApp();
  const empty = { ...SUMMARY, tracks: [], counts: {} };
  const res = await post(app, { tracks: `${TRACKS_HEADER}\n`, summary: JSON.stringify(empty) });
  assert.equal(res.status, 201);
});

test('a save failure is a 500 and leaves no files behind', async () => {
  const before = (await readdir(resultsDir)).length;
  const { app } = makeApp({ failSave: true });

  const res = await post(app);

  assert.equal(res.status, 500);
  assert.deepEqual(res.body, { error: 'Error saving the finished job' });
  assert.equal((await readdir(resultsDir)).length, before);
});
