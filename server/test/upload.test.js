import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, writeFile, rm, unlink, readdir } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

// Set env vars at module level BEFORE importing app so config picks them up.
// dotenv won't override env vars that are already set.
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-upload-test-'));
const resultsDir = await mkdtemp(path.join(tmpdir(), 'cf-upload-results-'));
const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-upload-jobs-'));

process.env.VIDEOS_DIR = videosDir;
process.env.RESULTS_DIR = resultsDir;
process.env.JOBS_DIR = jobsDir;
process.env.MAX_UPLOAD_MB = '1'; // 1 MB so the 413 test can use a small buffer

const { default: app } = await import('../app.js');
const { default: supertest } = await import('supertest');
const request = supertest(app);

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
  await rm(resultsDir, { recursive: true, force: true });
  await rm(jobsDir, { recursive: true, force: true });
});

test('POST /api/videos returns 400 when no file is sent', async () => {
  const res = await request.post('/api/videos');
  assert.equal(res.status, 400);
  assert.ok(res.body.error);
});

test('POST /api/videos returns 400 for wrong extension', async () => {
  const res = await request
    .post('/api/videos')
    .attach('video', Buffer.from('data'), { filename: 'clip.exe', contentType: 'application/octet-stream' });
  assert.equal(res.status, 400);
});

test('POST /api/videos returns 400 for a dot-file name', async () => {
  const res = await request
    .post('/api/videos')
    .attach('video', Buffer.from('data'), { filename: '.env', contentType: 'application/octet-stream' });
  assert.equal(res.status, 400);
});

test('POST /api/videos returns 201 and filename on success', async () => {
  const res = await request
    .post('/api/videos')
    .attach('video', Buffer.from('fake-video-data'), { filename: 'myclip.mp4', contentType: 'video/mp4' });
  assert.equal(res.status, 201);
  assert.equal(res.body.filename, 'myclip.mp4');
  const files = await readdir(videosDir);
  assert.ok(files.includes('myclip.mp4'));
  await unlink(path.join(videosDir, 'myclip.mp4'));
});

test('POST /api/videos adds numeric suffix on name collision', async () => {
  await writeFile(path.join(videosDir, 'clip.mp4'), 'existing');
  const res = await request
    .post('/api/videos')
    .attach('video', Buffer.from('new-data'), { filename: 'clip.mp4', contentType: 'video/mp4' });
  assert.equal(res.status, 201);
  assert.equal(res.body.filename, 'clip-1.mp4');
  await unlink(path.join(videosDir, 'clip.mp4'));
  await unlink(path.join(videosDir, 'clip-1.mp4'));
});

test('POST /api/videos returns 413 when file exceeds size limit', async () => {
  const bigBuffer = Buffer.alloc(2 * 1024 * 1024); // 2 MB, over the 1 MB limit
  const res = await request
    .post('/api/videos')
    .attach('video', bigBuffer, { filename: 'big.mp4', contentType: 'video/mp4' });
  assert.equal(res.status, 413);
});

test('uploaded file appears in GET /api/videos', async () => {
  await request
    .post('/api/videos')
    .attach('video', Buffer.from('fake'), { filename: 'listed.mp4', contentType: 'video/mp4' });
  const res = await request.get('/api/videos');
  assert.equal(res.status, 200);
  assert.ok(res.body.includes('listed.mp4'));
  await unlink(path.join(videosDir, 'listed.mp4'));
});
