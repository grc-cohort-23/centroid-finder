import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, writeFile, rm } from 'fs/promises';
import { tmpdir } from 'os';
import { join } from 'path';
import { EventEmitter } from 'events';

// config.js reads JOBS_DIR once, when it is first imported, and jobRunner.js pulls it in
// through jobStore.js. So the temp directory has to exist and JOBS_DIR has to be set BEFORE
// those modules are imported. (A static `import { runJob } ...` at the top of this file would
// load config.js first and the job files would land in the real server/jobs folder, which
// doesn't exist on a fresh clone.) This is the same pattern routes.test.js uses.
// `node --test` runs every test file in its own process, so the env var can't leak elsewhere.
const jobsDir = await mkdtemp(join(tmpdir(), 'cf-jobrunner-test-jobs-'));
const outputDir = await mkdtemp(join(tmpdir(), 'cf-jobrunner-test-results-'));
process.env.JOBS_DIR = jobsDir;

const { runJob } = await import('../lib/jobRunner.js');
const { createFileJobStore } = await import('../lib/jobStore.js');
const store = createFileJobStore({ jobsDir });
const { saveJob, getJob } = store;

after(async () => {
  await rm(jobsDir, { recursive: true, force: true });
  await rm(outputDir, { recursive: true, force: true });
});

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

/**
 * Returns a fake ChildProcess-like EventEmitter that runJob can drive, so the tests
 * never need Java on the PATH. It exposes helpers to trigger stderr output, 'exit'
 * and 'error' at will.
 */
function makeFakeChild() {
  const child = new EventEmitter();

  // Mimic the stderr stream: an EventEmitter with a 'data' event.
  child.stderr = new EventEmitter();
  child.unref = () => {};

  child.emitStderr = (text) => child.stderr.emit('data', Buffer.from(text));
  child.emitExit = (code) => child.emit('exit', code);
  child.emitError = (err) => child.emit('error', err);

  return child;
}

/**
 * Creates a "processing" job record, starts runJob with a fake child, and returns
 * everything a test needs to drive and inspect the run.
 *
 * @param {string} jobId - a UUID (getJob rejects anything that isn't one)
 * @returns {Promise<{ child: object, outputPath: string, spawnCalls: Array }>}
 */
async function startFakeJob(jobId) {
  const outputPath = join(outputDir, `${jobId}.csv`);
  await saveJob({ jobId, status: 'processing' });

  const child = makeFakeChild();
  const spawnCalls = [];
  const spawnFn = (...args) => {
    spawnCalls.push(args);
    return child;
  };

  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    targetColor: 'ff0000',
    threshold: '50',
    spawnFn,
    updateJob: store.updateJob,
  });

  return { child, outputPath, spawnCalls };
}

/** Gives runJob's async exit/error handler time to finish writing the job file. */
const settle = () => new Promise((resolve) => setTimeout(resolve, 20));

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

test('spawns java -jar with the JAR argument order the processor expects', async () => {
  const { spawnCalls } = await startFakeJob('aaaaaaaa-0000-4000-8000-000000000000');

  assert.equal(spawnCalls.length, 1);
  const [command, args] = spawnCalls[0];
  assert.equal(command, 'java');
  assert.deepEqual(args.slice(0, 1), ['-jar']);
  assert.equal(args[1], '/fake/videoprocessor.jar');
  assert.equal(args[2], '/fake/video.mp4');
  assert.ok(args[3].endsWith('aaaaaaaa-0000-4000-8000-000000000000.csv'));
  assert.deepEqual(args.slice(4), ['ff0000', '50']);
});

test('exit 0 with a CSV file sets the job to done with the result path', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000001';
  const { child, outputPath } = await startFakeJob(jobId);

  // The CSV must exist before 'exit' fires, because the exit handler checks for it.
  await writeFile(outputPath, 'timestamp,x,y\n0.00,10,20\n');
  child.emitExit(0);
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'done');
  assert.equal(job.result, `/results/${jobId}.csv`);
});

test('exit 0 without a CSV file sets the job to error', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000002';
  const { child } = await startFakeJob(jobId); // the CSV is never created

  child.emitExit(0);
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'error');
  assert.ok(job.error.includes('Error processing video'));
  assert.ok(job.error.includes('exited with code 0'));
});

test('non-zero exit sets the job to error with the exit code (stderr goes to the log, not the client)', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000003';
  const { child } = await startFakeJob(jobId);

  child.emitStderr('Invalid color argument');
  child.emitExit(1);
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'error');
  assert.ok(job.error.includes('exited with code 1'));
  // Raw stderr must NOT be in the job error (it was logged to console.error instead)
  assert.equal(job.error.includes('Invalid color argument'), false);
});

test('non-zero exit sets the job to error even when a CSV exists', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000005';
  const { child, outputPath } = await startFakeJob(jobId);

  // A job is done only when the exit code is 0 AND the CSV exists, so a leftover or
  // partial CSV must not turn a failed run into a "done" job.
  await writeFile(outputPath, 'timestamp,x,y\n');
  child.emitExit(2);
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'error');
});

test('spawn error event sets the job to error with a short message (raw error goes to the log)', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000004';
  const { child } = await startFakeJob(jobId);

  child.emitError(new Error('spawn ENOENT'));
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'error');
  assert.ok(job.error.includes('could not start the processor'));
  // Raw error message must NOT be in the job record
  assert.equal(job.error.includes('spawn ENOENT'), false);
});

test('a synchronous spawn failure throws to the caller instead of becoming a rejected promise', () => {
  // routes/process.js calls runJob inside a try/catch and answers 500 "Error starting job"
  // when it throws. That only works if runJob throws synchronously, which is why it must
  // not be an async function.
  assert.throws(
    () =>
      runJob({
        jobId: 'aaaaaaaa-0000-4000-8000-000000000006',
        jarPath: '/fake/videoprocessor.jar',
        videoPath: '/fake/video.mp4',
        outputPath: join(outputDir, 'never-written.csv'),
        targetColor: 'ff0000',
        threshold: '50',
        updateJob: store.updateJob,
        spawnFn: () => {
          throw new TypeError('bad spawn arguments');
        },
      }),
    /bad spawn arguments/
  );
});

// --- mode param tests ---

test('with mode=color spawns TrackingApp with named flags instead of VideoSummaryApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000010';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    targetColor: 'ff0000',
    threshold: '50',
    mode: 'color',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  assert.equal(spawnCalls.length, 1);
  const [cmd, args] = spawnCalls[0];
  assert.equal(cmd, 'java');
  assert.deepEqual(args.slice(0, 2), ['-cp', '/fake/videoprocessor.jar']);
  assert.equal(args[2], 'TrackingApp');
  assert.ok(args.includes('--input'));
  assert.ok(args.includes('--output'));
  assert.ok(args.includes('--summary'));
  assert.ok(args.includes('--mode'));
  assert.equal(args[args.indexOf('--mode') + 1], 'color');
  assert.ok(args.includes('--color'));
  assert.ok(args.includes('--threshold'));
});

test('with mode=click spawns TrackingApp with --box and no --color or --threshold', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000011';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'click',
    box: '10,20,50,80',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'click');
  assert.ok(args.includes('--box'));
  assert.equal(args[args.indexOf('--box') + 1], '10,20,50,80');
  assert.equal(args.includes('--color'), false);
  assert.equal(args.includes('--threshold'), false);
});

test('with mode, exit 0 and CSV present, result is {tracks, summary, annotated: null} when no annotated path given', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000012';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'color',
    targetColor: 'ff0000',
    threshold: '50',
    spawnFn: () => child,
    updateJob: store.updateJob,
  });

  await writeFile(outputPath, 'timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h\n');
  child.emitExit(0);
  await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'done');
  assert.deepEqual(job.result, {
    tracks: `/results/${jobId}.tracks.csv`,
    summary: `/results/${jobId}.summary.json`,
    annotated: null,
  });
});

test('with mode and annotatedPath, --annotated flag is passed to TrackingApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000013';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  const annotatedPath = join(outputDir, `${jobId}.annotated.mp4`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    annotatedPath,
    mode: 'color',
    targetColor: 'ff0000',
    threshold: '50',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.ok(args.includes('--annotated'));
  assert.equal(args[args.indexOf('--annotated') + 1], annotatedPath);
});

test('with mode and annotatedPath, result includes annotated path when file exists', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000014';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  const annotatedPath = join(outputDir, `${jobId}.annotated.mp4`);
  await saveJob({ jobId, status: 'processing' });

  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    annotatedPath,
    mode: 'color',
    targetColor: 'ff0000',
    threshold: '50',
    spawnFn: () => child,
    updateJob: store.updateJob,
  });

  await writeFile(outputPath, 'timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h\n');
  await writeFile(annotatedPath, ''); // processor wrote the annotated video
  child.emitExit(0);
  await settle(); await settle(); // extra access call needs more time on slow FS

  const job = await getJob(jobId);
  assert.equal(job.status, 'done');
  assert.equal(job.result.annotated, `/results/${jobId}.annotated.mp4`);
});

test('with mode and annotatedPath, result has annotated: null when processor did not write the file', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000015';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  const annotatedPath = join(outputDir, `${jobId}.annotated.mp4`);
  await saveJob({ jobId, status: 'processing' });

  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    annotatedPath,
    mode: 'color',
    targetColor: 'ff0000',
    threshold: '50',
    spawnFn: () => child,
    updateJob: store.updateJob,
  });

  await writeFile(outputPath, 'timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h\n');
  // annotatedPath is NOT written — simulates no detections
  child.emitExit(0);
  await settle(); await settle();

  const job = await getJob(jobId);
  assert.equal(job.status, 'done');
  assert.equal(job.result.annotated, null);
});

// --- objects mode param tests ---

test('with mode=objects and classes, --classes flag is passed to TrackingApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000016';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'objects',
    classes: 'person,car',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'objects');
  assert.ok(args.includes('--classes'));
  assert.equal(args[args.indexOf('--classes') + 1], 'person,car');
  assert.equal(args.includes('--color'), false);
  assert.equal(args.includes('--threshold'), false);
});

test('with mode=objects and confidence, --confidence flag is passed to TrackingApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000017';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'objects',
    confidence: '0.6',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.ok(args.includes('--confidence'));
  assert.equal(args[args.indexOf('--confidence') + 1], '0.6');
});

test('with mode=objects and no optional params, no --classes or --confidence flags are added', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000018';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'objects',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'objects');
  assert.equal(args.includes('--classes'), false);
  assert.equal(args.includes('--confidence'), false);
});

// --- animals mode param tests ---

test('with mode=animals and confidence, --confidence flag is passed to TrackingApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000019';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'animals',
    confidence: '0.5',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'animals');
  assert.ok(args.includes('--confidence'));
  assert.equal(args[args.indexOf('--confidence') + 1], '0.5');
  assert.equal(args.includes('--classes'), false);
});

test('with mode=animals and no confidence, no --confidence flag is added', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000020';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'animals',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'animals');
  assert.equal(args.includes('--confidence'), false);
  assert.equal(args.includes('--classes'), false);
});

// --- cars mode param tests ---

test('with mode=cars and line, --line flag is passed to TrackingApp', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000021';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'cars',
    line: '0,60,120,60',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.equal(args[args.indexOf('--mode') + 1], 'cars');
  assert.ok(args.includes('--line'));
  assert.equal(args[args.indexOf('--line') + 1], '0,60,120,60');
  assert.equal(args.includes('--classes'), false);
});

test('with mode=cars and confidence, --confidence is passed and --line is omitted without line', async () => {
  const jobId = 'aaaaaaaa-0000-4000-8000-000000000022';
  const outputPath = join(outputDir, `${jobId}.tracks.csv`);
  const summaryPath = join(outputDir, `${jobId}.summary.json`);
  await saveJob({ jobId, status: 'processing' });

  const spawnCalls = [];
  const child = makeFakeChild();
  runJob({
    jobId,
    jarPath: '/fake/videoprocessor.jar',
    videoPath: '/fake/video.mp4',
    outputPath,
    summaryPath,
    mode: 'cars',
    confidence: '0.5',
    spawnFn: (...args) => { spawnCalls.push(args); return child; },
    updateJob: store.updateJob,
  });

  const [, args] = spawnCalls[0];
  assert.ok(args.includes('--confidence'));
  assert.equal(args[args.indexOf('--confidence') + 1], '0.5');
  assert.equal(args.includes('--line'), false);
});

test('a job that runs past the time limit is killed and marked as an error', async () => {
  const jobId = '7f1c2b9e-3a4d-4c6f-9b21-5e8d0a7c4f13';
  await saveJob({ jobId, status: 'processing' });
  const child = makeFakeChild();
  const signals = [];
  child.kill = (signal) => { signals.push(signal); child.emitExit(null); };

  const finished = new Promise((resolve) => {
    runJob({
      jobId,
      jarPath: '/fake/videoprocessor.jar',
      videoPath: '/fake/video.mp4',
      outputPath: join(outputDir, `${jobId}.csv`),
      targetColor: 'ff0000',
      threshold: '50',
      timeoutMs: 20,
      spawnFn: () => child,
      updateJob: async (id, changes) => { await store.updateJob(id, changes); resolve(); },
    });
  });
  // The runner's timer is unref'd, so keep the test process alive while it waits.
  const keepAlive = setInterval(() => {}, 10);
  await finished;
  clearInterval(keepAlive);

  assert.deepEqual(signals, ['SIGKILL']);
  const job = await getJob(jobId);
  assert.equal(job.status, 'error');
  assert.match(job.error, /stopped after/);
});
