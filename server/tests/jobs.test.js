const jobs = require('../jobs');

const sampleJob = (id) => ({
  id,
  filename: 'intro.mp4',
  targetColor: 'ff0000',
  threshold: 120,
});

describe('jobs module', () => {
  test('createJob saves a new job as processing', () => {
    jobs.createJob(sampleJob('job-1'));

    expect(jobs.getJob('job-1')).toMatchObject({
      id: 'job-1',
      filename: 'intro.mp4',
      targetColor: 'ff0000',
      threshold: 120,
      status: 'processing',
      result: null,
      error: null,
    });
  });

  test('createJob records when the job was created', () => {
    jobs.createJob(sampleJob('job-2'));

    expect(jobs.getJob('job-2').createdAt).toEqual(expect.any(String));
  });

  test('updateJob marks a job done with its result', () => {
    jobs.createJob(sampleJob('job-3'));
    jobs.updateJob('job-3', { status: 'done', result: '/results/intro.mp4.csv' });

    expect(jobs.getJob('job-3')).toMatchObject({
      status: 'done',
      result: '/results/intro.mp4.csv',
      error: null,
    });
  });

  test('updateJob marks a job as an error with its message', () => {
    jobs.createJob(sampleJob('job-4'));
    jobs.updateJob('job-4', { status: 'error', error: 'Error processing video: boom' });

    expect(jobs.getJob('job-4')).toMatchObject({
      status: 'error',
      result: null,
      error: 'Error processing video: boom',
    });
  });

  test('updateJob only changes the job it is given', () => {
    jobs.createJob(sampleJob('job-5'));
    jobs.createJob(sampleJob('job-6'));
    jobs.updateJob('job-5', { status: 'done', result: '/results/intro.mp4.csv' });

    expect(jobs.getJob('job-6').status).toBe('processing');
  });

  test('createJob stores no region by default', () => {
    jobs.createJob(sampleJob('job-7'));

    expect(jobs.getJob('job-7').region).toBeNull();
  });

  test('createJob stores the region when one is given', () => {
    jobs.createJob({ ...sampleJob('job-8'), region: '10,20,30,40' });

    expect(jobs.getJob('job-8').region).toBe('10,20,30,40');
  });

  test('getJob returns null for an unknown ID', () => {
    expect(jobs.getJob('does-not-exist')).toBeNull();
  });

  test('hasActiveJob is true only while a video is processing or queued', () => {
    jobs.createJob({ ...sampleJob('active-1'), filename: 'busy.mp4' });
    expect(jobs.hasActiveJob('busy.mp4')).toBe(true);

    jobs.updateJob('active-1', { status: 'queued' });
    expect(jobs.hasActiveJob('busy.mp4')).toBe(true);

    jobs.updateJob('active-1', { status: 'done', result: '/results/busy.mp4.csv' });
    expect(jobs.hasActiveJob('busy.mp4')).toBe(false);
    expect(jobs.hasActiveJob('other.mp4')).toBe(false);
  });

  test('failActiveJobs marks running and queued jobs as errors, and leaves finished ones', () => {
    jobs.createJob({ ...sampleJob('fa-running'), filename: 'fa1.mp4' });
    jobs.createJob({ ...sampleJob('fa-queued'), filename: 'fa2.mp4' });
    jobs.updateJob('fa-queued', { status: 'queued' });
    jobs.createJob({ ...sampleJob('fa-done'), filename: 'fa3.mp4' });
    jobs.updateJob('fa-done', { status: 'done', result: '/results/fa3.mp4.csv' });

    jobs.failActiveJobs('restarted');

    expect(jobs.getJob('fa-running')).toMatchObject({ status: 'error', error: 'restarted' });
    expect(jobs.getJob('fa-queued')).toMatchObject({ status: 'error', error: 'restarted' });
    expect(jobs.getJob('fa-done').status).toBe('done');
  });
});
