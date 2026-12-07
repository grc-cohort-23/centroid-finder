const fs = require('fs');
const path = require('path');

// Fake Java so the tests don't run the real processor.
jest.mock('child_process', () => ({ spawn: jest.fn() }));
const { spawn } = require('child_process');
const { fakeProcess } = require('./fakeProcess');

const config = require('../config');
const jobs = require('../jobs');
const { runJob, resetQueue } = require('../runner');

let jobCount = 0;

// Creates a job in the database the way the POST route does, and returns it.
function newJob(filename = 'ensantina.mp4') {
  jobCount += 1;
  const job = { id: `runner-${jobCount}`, filename, targetColor: 'ff0000', threshold: 120 };
  jobs.createJob(job);
  return job;
}

// Starts the job against a fake Java process and returns that process.
function start(job) {
  const proc = fakeProcess();
  spawn.mockReturnValue(proc);
  runJob(job);
  return proc;
}

const csvPathFor = (filename) => path.join(config.RESULTS_DIR, `${filename}.csv`);

describe('runJob', () => {
  beforeEach(() => {
    resetQueue();
    spawn.mockReset();
    fs.writeFileSync(config.JAR_PATH, '');
  });

  test('runs the jar with the video, CSV path, color and threshold', () => {
    const job = newJob();
    start(job);

    expect(spawn).toHaveBeenCalledWith('java', [
      '-jar', config.JAR_PATH,
      path.join(config.VIDEO_DIR, 'ensantina.mp4'),
      csvPathFor('ensantina.mp4'),
      'ff0000',
      '120',
    ]);
  });

  test('passes the region as a fifth argument when the job has one', () => {
    const job = { ...newJob(), region: '40,60,300,200' };
    start(job);

    expect(spawn.mock.calls[0][1]).toEqual([
      '-jar', config.JAR_PATH,
      path.join(config.VIDEO_DIR, 'ensantina.mp4'),
      csvPathFor('ensantina.mp4'),
      'ff0000',
      '120',
      '40,60,300,200',
    ]);
  });

  test('passes no region argument when the job has none', () => {
    start(newJob());

    expect(spawn.mock.calls[0][1]).toHaveLength(6);
  });

  test('names the result file after the video', () => {
    const job = newJob('my clip.mov');
    start(job);

    expect(spawn.mock.calls[0][1][3]).toBe(path.join(config.RESULTS_DIR, 'my clip.mov.csv'));
  });

  test('leaves the job processing until Java finishes', () => {
    const job = newJob();
    start(job);

    expect(jobs.getJob(job.id).status).toBe('processing');
  });

  test('saves the percent from the PROGRESS lines Java prints', () => {
    const job = newJob();
    const java = start(job);

    java.stdout.emit('data', Buffer.from('PROGRESS 10\nPROGRESS 42\n'));

    expect(jobs.getJob(job.id).progress).toBe(42);
  });

  test('handles a PROGRESS line that arrives in two chunks', () => {
    const job = newJob();
    const java = start(job);

    java.stdout.emit('data', Buffer.from('PROGRESS 5'));
    expect(jobs.getJob(job.id).progress).toBeNull();

    java.stdout.emit('data', Buffer.from('7\n'));
    expect(jobs.getJob(job.id).progress).toBe(57);
  });

  test('ignores other lines Java prints', () => {
    const job = newJob();
    const java = start(job);

    java.stdout.emit('data', Buffer.from('hello\nPROGRESS abc\nPROGRESS 999999\n'));

    expect(jobs.getJob(job.id).progress).toBeNull();
  });

  test('sets progress to 100 when the job finishes', () => {
    const job = newJob();
    const java = start(job);

    java.stdout.emit('data', Buffer.from('PROGRESS 99\n'));
    fs.writeFileSync(csvPathFor(job.filename), 'frame,x,y\n');
    java.emit('close', 0);

    expect(jobs.getJob(job.id)).toMatchObject({ status: 'done', progress: 100 });
  });

  test('marks the job done when Java succeeds and writes the CSV', () => {
    const job = newJob();
    const java = start(job);

    fs.writeFileSync(csvPathFor(job.filename), 'frame,x,y\n');
    java.emit('close', 0);

    expect(jobs.getJob(job.id)).toMatchObject({
      status: 'done',
      result: '/results/ensantina.mp4.csv',
      error: null,
    });
  });

  test('removes an old CSV so it cannot be mistaken for a new result', () => {
    const job = newJob();
    fs.writeFileSync(csvPathFor(job.filename), 'stale results\n');
    const java = start(job);

    expect(fs.existsSync(csvPathFor(job.filename))).toBe(false);

    // Java exits cleanly but never wrote a new CSV.
    java.emit('close', 0);

    expect(jobs.getJob(job.id).status).toBe('error');
  });

  test('marks an error when Java exits non-zero, even if a CSV was written', () => {
    const job = newJob();
    const java = start(job);

    fs.writeFileSync(csvPathFor(job.filename), 'frame,x,y\n');
    java.emit('close', 1);

    expect(jobs.getJob(job.id)).toMatchObject({
      status: 'error',
      error: 'Error processing video: processor exited with code 1',
    });
  });

  test('uses the last real line of Java\'s error output as the message', () => {
    const job = newJob();
    const java = start(job);

    java.stderr.emit('data', Buffer.from([
      '[swscaler @ 0x1] deprecated pixel format',
      'java.io.IOException: Could not open video',
      '    at JavaCvFrameSource.open(JavaCvFrameSource.java:20)',
      '    at VideoSummaryApp.main(VideoSummaryApp.java:12)',
      '',
    ].join('\n')));
    java.emit('close', 1);

    expect(jobs.getJob(job.id)).toMatchObject({
      status: 'error',
      error: 'Error processing video: java.io.IOException: Could not open video',
    });
  });

  test('falls back to the exit code when Java prints no error', () => {
    const job = newJob();
    const java = start(job);

    java.emit('close', 2);

    expect(jobs.getJob(job.id).error).toBe('Error processing video: processor exited with code 2');
  });

  test('marks an error when Java cannot be started', () => {
    const job = newJob();
    const java = start(job);

    java.emit('error', new Error('spawn java ENOENT'));

    expect(jobs.getJob(job.id)).toMatchObject({
      status: 'error',
      error: 'Error processing video: spawn java ENOENT',
    });
  });

  test('marks an error without starting Java when the jar is missing', () => {
    fs.rmSync(config.JAR_PATH);
    const job = newJob();

    runJob(job);

    expect(spawn).not.toHaveBeenCalled();
    expect(jobs.getJob(job.id).status).toBe('error');
    expect(jobs.getJob(job.id).error).toMatch(/processor jar not found/);
  });
});

describe('runJob with several videos at once', () => {
  let procs;
  let savedLimit;

  // Every spawn gets its own fake Java process, so the tests can finish them one by one.
  beforeEach(() => {
    resetQueue();
    spawn.mockReset();
    procs = [];
    spawn.mockImplementation(() => {
      const proc = fakeProcess();
      procs.push(proc);
      return proc;
    });
    fs.writeFileSync(config.JAR_PATH, '');
    savedLimit = config.MAX_CONCURRENT_JOBS;
    config.MAX_CONCURRENT_JOBS = 2;
  });

  afterEach(() => {
    config.MAX_CONCURRENT_JOBS = savedLimit;
  });

  const finish = (job, proc) => {
    fs.writeFileSync(csvPathFor(job.filename), 'frame,x,y');
    proc.emit('close', 0);
  };

  test('runs up to the limit at once and queues the rest', () => {
    const [a, b, c] = ['a.mp4', 'b.mp4', 'c.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);
    runJob(c);

    expect(spawn).toHaveBeenCalledTimes(2);
    expect(jobs.getJob(a.id).status).toBe('processing');
    expect(jobs.getJob(b.id).status).toBe('processing');
    expect(jobs.getJob(c.id).status).toBe('queued');
  });

  test('starts the next queued job when a running one finishes', () => {
    const [a, b, c] = ['a.mp4', 'b.mp4', 'c.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);
    runJob(c);

    finish(a, procs[0]);

    expect(spawn).toHaveBeenCalledTimes(3);
    expect(jobs.getJob(a.id).status).toBe('done');
    expect(jobs.getJob(c.id).status).toBe('processing');
  });

  test('starts queued jobs in the order they arrived', () => {
    config.MAX_CONCURRENT_JOBS = 1;
    const [a, b, c] = ['a.mp4', 'b.mp4', 'c.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);
    runJob(c);

    finish(a, procs[0]);
    expect(jobs.getJob(b.id).status).toBe('processing');
    expect(jobs.getJob(c.id).status).toBe('queued');

    finish(b, procs[1]);
    expect(jobs.getJob(c.id).status).toBe('processing');
  });

  test('a failed job also frees its slot', () => {
    const [a, b, c] = ['a.mp4', 'b.mp4', 'c.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);
    runJob(c);

    procs[0].emit('close', 1);

    expect(jobs.getJob(a.id).status).toBe('error');
    expect(jobs.getJob(c.id).status).toBe('processing');
  });

  test('frees the slot only once when both error and close fire', () => {
    config.MAX_CONCURRENT_JOBS = 1;
    const [a, b, c] = ['a.mp4', 'b.mp4', 'c.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);
    runJob(c);

    procs[0].emit('error', new Error('boom'));
    procs[0].emit('close', 1);

    // Only b may have started; c must still be waiting.
    expect(spawn).toHaveBeenCalledTimes(2);
    expect(jobs.getJob(b.id).status).toBe('processing');
    expect(jobs.getJob(c.id).status).toBe('queued');
  });

  test('a missing jar fails the job and moves on to the next one', () => {
    config.MAX_CONCURRENT_JOBS = 1;
    fs.rmSync(config.JAR_PATH, { force: true });
    const [a, b] = ['a.mp4', 'b.mp4'].map((name) => newJob(name));
    runJob(a);
    runJob(b);

    expect(jobs.getJob(a.id).status).toBe('error');
    expect(jobs.getJob(b.id).status).toBe('error');
    expect(spawn).not.toHaveBeenCalled();
  });
});
