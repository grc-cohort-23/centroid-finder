// The Docker image serves the built frontend from Express. This checks that the app still
// starts when frontend-dist/ exists (an Express 5 wildcard mistake throws at startup) and that
// unknown page URLs fall back to index.html so React Router can handle them.

import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

const distDir = await mkdtemp(path.join(tmpdir(), 'cf-spa-dist-'));
const videosDir = await mkdtemp(path.join(tmpdir(), 'cf-spa-videos-'));
await writeFile(path.join(distDir, 'index.html'), '<html>spa shell</html>');
// Set before importing the app so config.js picks it up.
process.env.FRONTEND_DIST = distDir;
process.env.VIDEOS_DIR = videosDir;

const { createApp } = await import('../app.js');
const { default: supertest } = await import('supertest');

after(async () => {
  await rm(distDir, { recursive: true, force: true });
  await rm(videosDir, { recursive: true, force: true });
});

test('createApp starts when frontend-dist exists and serves index.html', async () => {
  const res = await supertest(createApp()).get('/');
  assert.equal(res.status, 200);
  assert.match(res.text, /spa shell/);
});

test('an unknown page URL falls back to index.html', async () => {
  const res = await supertest(createApp()).get('/preview/ball.mp4');
  assert.equal(res.status, 200);
  assert.match(res.text, /spa shell/);
});

test('API routes still win over the fallback', async () => {
  const res = await supertest(createApp()).get('/api/videos');
  assert.equal(res.status, 200);
  assert.ok(Array.isArray(res.body));
});
