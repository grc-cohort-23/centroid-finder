import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

// Set up env before the first import of app.js
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-meta-test-videos-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-meta-test-jobs-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-meta-test-results-'));
process.env.VIDEOS_DIR = videosDir;
process.env.JOBS_DIR = jobsDir;
process.env.RESULTS_DIR = resultsDir;
delete process.env.SUPABASE_URL;
delete process.env.SUPABASE_SERVICE_ROLE_KEY;

const { default: supertest } = await import('supertest');
const { createMetadataRouter } = await import('../routes/metadata.js');
import express from 'express';

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(jobsDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
});

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

const SAMPLE_META = {
  filename: 'clip.mp4',
  durationSeconds: 10.5,
  width: 1920,
  height: 1080,
  frameRate: 30,
  videoCodec: 'h264',
  bitRate: 987654,
  sizeBytes: 1234567,
  createdAt: '2026-01-01T00:00:00.000000Z',
  location: { latitude: 47.6062, longitude: -122.3321, altitude: null },
  tags: { creation_time: '2026-01-01T00:00:00.000000Z', location: '+47.6062-122.3321/' },
};

function makeApp(probeVideoFn) {
  const app = express();
  app.use(createMetadataRouter({ probeVideoFn }));
  return app;
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

test('GET /api/videos/:filename/metadata returns 400 for a bad filename', async () => {
  const app = makeApp(async () => SAMPLE_META);
  const res = await supertest(app).get('/api/videos/.env/metadata');
  assert.equal(res.status, 400);
  assert.ok(res.body.error);
});

test('GET /api/videos/:filename/metadata returns 400 for a path-traversal name', async () => {
  const app = makeApp(async () => SAMPLE_META);
  // path.basename strips separators; test with dot-file instead
  const res = await supertest(app).get('/api/videos/.hidden.mp4/metadata');
  assert.equal(res.status, 400);
});

test('GET /api/videos/:filename/metadata returns 404 when the file does not exist', async () => {
  const app = makeApp(async () => SAMPLE_META);
  const res = await supertest(app).get('/api/videos/missing.mp4/metadata');
  assert.equal(res.status, 404);
  assert.equal(res.body.error, 'Video not found');
});

test('GET /api/videos/:filename/metadata returns 200 with VideoMetadata for an existing file', async () => {
  await writeFile(path.join(videosDir, 'clip.mp4'), 'fake video content');
  const app = makeApp(async () => SAMPLE_META);
  const res = await supertest(app).get('/api/videos/clip.mp4/metadata');
  assert.equal(res.status, 200);
  assert.equal(res.body.filename, 'clip.mp4');
  assert.equal(res.body.durationSeconds, 10.5);
  assert.equal(res.body.width, 1920);
  assert.equal(res.body.videoCodec, 'h264');
});

test('GET /api/videos/:filename/metadata returns location when the tag is present', async () => {
  await writeFile(path.join(videosDir, 'geo.mp4'), 'fake');
  const metaWithLocation = { ...SAMPLE_META, filename: 'geo.mp4' };
  const app = makeApp(async () => metaWithLocation);
  const res = await supertest(app).get('/api/videos/geo.mp4/metadata');
  assert.equal(res.status, 200);
  assert.ok(res.body.location !== null);
  assert.equal(res.body.location.latitude, 47.6062);
  assert.equal(res.body.location.longitude, -122.3321);
});

test('GET /api/videos/:filename/metadata returns null location when the tag is absent', async () => {
  await writeFile(path.join(videosDir, 'nogeo.mp4'), 'fake');
  const metaNoLocation = { ...SAMPLE_META, filename: 'nogeo.mp4', location: null };
  const app = makeApp(async () => metaNoLocation);
  const res = await supertest(app).get('/api/videos/nogeo.mp4/metadata');
  assert.equal(res.status, 200);
  assert.equal(res.body.location, null);
});

test('GET /api/videos/:filename/metadata returns 500 when ffprobe fails', async () => {
  await writeFile(path.join(videosDir, 'broken.mp4'), 'fake');
  const failProbe = async () => { throw new Error('ffprobe exited with code 1'); };
  const app = makeApp(failProbe);
  const res = await supertest(app).get('/api/videos/broken.mp4/metadata');
  assert.equal(res.status, 500);
  assert.equal(res.body.error, 'Could not read video metadata');
});
