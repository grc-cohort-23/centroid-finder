import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'fs/promises';
import { tmpdir } from 'os';
import path from 'path';

const jobsDir = await mkdtemp(path.join(tmpdir(), 'cf-jobstore-test-'));
const { createFileJobStore } = await import('../lib/jobStore.js');
const store = createFileJobStore({ jobsDir });

after(async () => {
  await rm(jobsDir, { recursive: true, force: true });
});

const BASE = '00000000-0000-4000-8000-00000000000';

test('saveJob and getJob round-trip', async () => {
  const jobId = `${BASE}0`;
  await store.saveJob({ jobId, status: 'processing', createdAt: '2026-01-01T00:00:00.000Z', sessionId: 'session-none' });
  const job = await store.getJob(jobId);
  assert.equal(job.jobId, jobId);
  assert.equal(job.status, 'processing');
});

test('getJob returns null for unknown UUID', async () => {
  assert.equal(await store.getJob('ffffffff-ffff-4fff-bfff-ffffffffffff'), null);
});

test('getJob returns null for non-UUID', async () => {
  assert.equal(await store.getJob('not-a-uuid'), null);
});

test('updateJob merges fields', async () => {
  const jobId = `${BASE}1`;
  await store.saveJob({ jobId, status: 'processing', createdAt: '2026-01-01T00:01:00.000Z', sessionId: 'session-none' });
  await store.updateJob(jobId, { status: 'done', result: '/results/x.csv' });
  const job = await store.getJob(jobId);
  assert.equal(job.status, 'done');
  assert.equal(job.result, '/results/x.csv');
});

test('updateJob is a no-op for unknown job', async () => {
  await assert.doesNotReject(() =>
    store.updateJob('ffffffff-ffff-4fff-bfff-ffffffffffff', { status: 'done' })
  );
});

test('listJobs returns all jobs newest first', async () => {
  const idA = `${BASE}2`;
  const idB = `${BASE}3`;
  await store.saveJob({ jobId: idA, status: 'done', createdAt: '2026-01-01T00:02:00.000Z', sessionId: 'session-none' });
  await store.saveJob({ jobId: idB, status: 'done', createdAt: '2026-01-01T00:03:00.000Z', sessionId: 'session-none' });
  const jobs = await store.listJobs();
  const ids = jobs.map((j) => j.jobId);
  assert.ok(ids.indexOf(idB) < ids.indexOf(idA));
});

test('listJobs respects limit', async () => {
  const jobs = await store.listJobs({ limit: 1 });
  assert.equal(jobs.length, 1);
});

test('listJobs filters by sessionId', async () => {
  const idC = `${BASE}4`;
  const idD = `${BASE}5`;
  await store.saveJob({ jobId: idC, status: 'done', createdAt: '2026-01-01T00:04:00.000Z', sessionId: 'session-a' });
  await store.saveJob({ jobId: idD, status: 'done', createdAt: '2026-01-01T00:05:00.000Z', sessionId: 'session-b' });
  const jobs = await store.listJobs({ sessionId: 'session-a' });
  assert.ok(jobs.every((j) => j.sessionId === 'session-a'));
  assert.ok(jobs.some((j) => j.jobId === idC));
});

test('markStuckJobsAsError sets processing jobs to error', async () => {
  const idE = `${BASE}6`;
  const idF = `${BASE}7`;
  await store.saveJob({ jobId: idE, status: 'processing', createdAt: '2026-01-01T00:06:00.000Z', sessionId: 'session-none' });
  await store.saveJob({ jobId: idF, status: 'done', createdAt: '2026-01-01T00:07:00.000Z', sessionId: 'session-none' });

  await store.markStuckJobsAsError();

  const stuck = await store.getJob(idE);
  assert.equal(stuck.status, 'error');
  assert.ok(stuck.error.includes('server restarted'));

  const done = await store.getJob(idF);
  assert.equal(done.status, 'done');
});

test('markStuckJobsAsError is a no-op when no jobs are processing', async () => {
  await assert.doesNotReject(() => store.markStuckJobsAsError());
});

test('listJobs skips old jobs that were saved without a sessionId', async () => {
  const idOld = `${BASE}8`;
  await store.saveJob({ jobId: idOld, status: 'done', createdAt: '2026-01-01T00:08:00.000Z' });
  const jobs = await store.listJobs({ sessionId: 'session-a' });
  assert.equal(jobs.some((j) => j.jobId === idOld), false);
});
