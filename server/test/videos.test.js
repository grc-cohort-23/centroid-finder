import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-videos-test-'));
process.env.VIDEOS_DIR = videosDir;

const { createApp } = await import('../app.js');
const { default: supertest } = await import('supertest');

after(async () => {
  await rm(videosDir, { recursive: true, force: true });
});

async function touch(filename) {
  await writeFile(path.join(videosDir, filename), '');
}

test('GET /api/videos lists mp4 files', async () => {
  await touch('real.mp4');
  const res = await supertest(createApp()).get('/api/videos');
  assert.equal(res.status, 200);
  assert.ok(res.body.includes('real.mp4'));
});

test('GET /api/videos excludes .tmp- partial uploads', async () => {
  await touch('.tmp-abc123.mp4');
  const res = await supertest(createApp()).get('/api/videos');
  assert.equal(res.status, 200);
  assert.equal(res.body.includes('.tmp-abc123.mp4'), false);
});

test('GET /api/videos excludes non-video files', async () => {
  await touch('notes.txt');
  const res = await supertest(createApp()).get('/api/videos');
  assert.equal(res.status, 200);
  assert.equal(res.body.includes('notes.txt'), false);
});

test('GET /videos/:filename returns 404 JSON for a file that does not exist', async () => {
  const res = await supertest(createApp()).get('/videos/does-not-exist.mp4');
  assert.equal(res.status, 404);
  assert.ok(res.body.error, 'should have an error field');
});

test('GET /videos/:filename does not return HTML for a missing file', async () => {
  const res = await supertest(createApp()).get('/videos/no-such-file.mp4');
  assert.ok(
    !res.headers['content-type']?.includes('text/html'),
    'should not return HTML for a missing video'
  );
});

test('GET /videos/ is not a missing-video 404, because the Video Chooser page lives at /videos', async () => {
  const res = await supertest(createApp()).get('/videos/');
  assert.ok(!res.body?.error, 'should fall through to the SPA fallback, not return the video 404 JSON');
});
