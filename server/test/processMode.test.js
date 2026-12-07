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

test('mode=objects needs no settings: every class, the default confidence, no extra flags', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=objects');

  assert.equal(res.status, 202);
  const args = spawned[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'objects');
  assert.ok(!args.includes('--classes') && !args.includes('--confidence'));
  assert.ok(!args.includes('--color') && !args.includes('--threshold') && !args.includes('--box'));
});

test('mode=objects forwards classes and confidence to TrackingApp', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=objects&classes=person,traffic%20light&confidence=0.55');

  assert.equal(res.status, 202);
  const args = spawned[0];
  assert.equal(args[args.indexOf('--classes') + 1], 'person,traffic light');
  assert.equal(args[args.indexOf('--confidence') + 1], '0.55');
});

test('mode=objects refuses bad classes with a 400 and starts no job', async () => {
  const { app, spawned } = makeApp();

  const odd = await supertest(app).post('/process/clip.mp4?mode=objects&classes=invalid!@%23');
  const empty = await supertest(app).post('/process/clip.mp4?mode=objects&classes=');
  const repeated = await supertest(app).post('/process/clip.mp4?mode=objects&classes=person&classes=car');

  for (const res of [odd, empty, repeated]) {
    assert.equal(res.status, 400);
    assert.match(res.body.error, /Invalid classes/);
  }
  assert.equal(spawned.length, 0);
});

test('mode=objects refuses a confidence outside 0 (exclusive) to 1 with a 400 and starts no job', async () => {
  const { app, spawned } = makeApp();

  for (const bad of ['0', '-0.2', '1.5', 'abc', '']) {
    const res = await supertest(app).post(`/process/clip.mp4?mode=objects&confidence=${bad}`);
    assert.equal(res.status, 400, `confidence=${bad}`);
    assert.match(res.body.error, /Invalid confidence/);
  }
  assert.equal(spawned.length, 0);
});

test('mode=objects accepts a confidence of exactly 1', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=objects&confidence=1');

  assert.equal(res.status, 202);
  assert.equal(spawned.length, 1);
});

test('mode=animals needs no settings: no extra flags, the processor uses the fixed animals and the default confidence', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=animals');

  assert.equal(res.status, 202);
  const args = spawned[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'animals');
  assert.ok(!args.includes('--classes') && !args.includes('--confidence'));
  assert.ok(!args.includes('--color') && !args.includes('--threshold') && !args.includes('--box'));
});

test('mode=animals forwards confidence to TrackingApp', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=animals&confidence=0.55');

  assert.equal(res.status, 202);
  assert.equal(spawned[0][spawned[0].indexOf('--confidence') + 1], '0.55');
});

test('mode=animals refuses a confidence outside 0 (exclusive) to 1 with a 400 and starts no job', async () => {
  const { app, spawned } = makeApp();

  for (const bad of ['0', '-0.2', '1.5', 'abc', '']) {
    const res = await supertest(app).post(`/process/clip.mp4?mode=animals&confidence=${bad}`);
    assert.equal(res.status, 400, `confidence=${bad}`);
    assert.match(res.body.error, /Invalid confidence/);
  }
  assert.equal(spawned.length, 0);
});

test('mode=animals ignores classes: the animal list is fixed, so --classes never reaches TrackingApp', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=animals&classes=person');

  assert.equal(res.status, 202);
  assert.ok(!spawned[0].includes('--classes'), 'the processor refuses --classes in the animals mode, so it must not be passed');
});

test('classes and confidence are ignored by the other modes, and objects settings never reach them', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?mode=motion&classes=person&confidence=0.5');

  assert.equal(res.status, 202);
  assert.ok(!spawned[0].includes('--classes') && !spawned[0].includes('--confidence'));
});

test('a request with no mode still runs the original positional JAR call', async () => {
  const { app, spawned } = makeApp();

  const res = await supertest(app).post('/process/clip.mp4?targetColor=FF0000&threshold=50');

  assert.equal(res.status, 202);
  assert.equal(spawned[0][0], '-jar');
});
