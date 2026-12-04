// Route-level checks for POST /process with a `mode`: which modes may run and which parameters each
// one needs. The processor is faked, so no Java is needed.

import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-pm-videos-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-pm-results-'));
await writeFile(path.join(videosDir, 'clip.mp4'), '');
// Set before the app modules load so config.js picks them up.
process.env.VIDEOS_DIR = videosDir;
process.env.RESULTS_DIR = resultsDir;

const { default: express } = await import('express');
const { default: supertest } = await import('supertest');
const { createProcessRouter } = await import('../routes/process.js');

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

/** An app whose store keeps jobs in memory and whose spawn function records its arguments. */
function makeApp({ modesFlag = true } = {}) {
  const spawned = [];
  const jobs = new Map();
  const store = {
    saveJob: async (job) => { jobs.set(job.jobId, job); },
    getJob: async (id) => jobs.get(id) ?? null,
    updateJob: async (id, changes) => { jobs.set(id, { ...jobs.get(id), ...changes }); },
  };
  const spawnFn = (command, args) => {
    spawned.push(args);
    return { stderr: { on() {} }, on() {}, unref() {} };
  };
  const app = express();
  app.use(createProcessRouter(store, { spawnFn, isEnabledFn: () => modesFlag, maxConcurrent: 50 }));
  return { app, spawned, jobs };
}

test('mode=motion needs no color, threshold or box and runs TrackingApp with --mode motion', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=motion');

  assert.equal(res.status, 202);
  assert.equal(spawned.length, 1);
  const args = spawned[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'motion');
  assert.ok(!args.includes('--color') && !args.includes('--threshold') && !args.includes('--box'));
});

test('mode=faces needs no settings and runs TrackingApp with --mode faces', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=faces');

  assert.equal(res.status, 202);
  const args = spawned[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'faces');
  assert.ok(!args.includes('--color') && !args.includes('--threshold') && !args.includes('--box'));
});

test('an unknown mode is refused', async () => {
  const { app } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=bugs');

  assert.equal(res.status, 400);
  assert.match(res.body.error, /Unknown mode/);
});

test('any mode is refused while the modes flag is off', async () => {
  const { app, spawned } = makeApp({ modesFlag: false });

  const res = await supertest(app).post('/process/clip.mp4?mode=motion');

  assert.equal(res.status, 400);
  assert.equal(spawned.length, 0);
});

test('mode=color still needs a color and a threshold', async () => {
  const { app } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=color');

  assert.equal(res.status, 400);
});

test('mode=click needs a valid box', async () => {
  const { app, spawned } = makeApp();

  const missing = await supertest(app).post('/process/clip.mp4?mode=click');
  const bad = await supertest(app).post('/process/clip.mp4?mode=click&box=1,2,0,4');
  const good = await supertest(app).post('/process/clip.mp4?mode=click&box=10,20,30,40');

  assert.equal(missing.status, 400);
  assert.equal(bad.status, 400);
  assert.equal(good.status, 202);
  assert.equal(spawned.length, 1);
});

test('a request with no mode still runs the original positional JAR call', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?targetColor=FF0000&threshold=50');

  assert.equal(res.status, 202);
  assert.equal(spawned[0][0], '-jar');
});
