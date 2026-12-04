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
