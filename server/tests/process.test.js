const fs = require('fs');
const path = require('path');
const request = require('supertest');

// Fake the runner so no Java process is started.
jest.mock('../runner', () => ({ runJob: jest.fn() }));
const { runJob } = require('../runner');

const app = require('../app');
const config = require('../config');
const jobs = require('../jobs');

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

beforeAll(() => {
  fs.writeFileSync(path.join(config.VIDEO_DIR, 'ensantina.mp4'), '');
});

beforeEach(() => {
  runJob.mockClear();
  // The runner is mocked, so jobs never finish; clear them so each test starts fresh.
  jobs.failActiveJobs('test reset');
});

describe('POST /process/:filename', () => {
  const post = (query) => request(app).post(`/process/ensantina.mp4${query}`);

  test('returns 202 with a jobId', async () => {
    const res = await post('?targetColor=ff0000&threshold=120');

    expect(res.status).toBe(202);
    expect(res.body).toEqual({ jobId: expect.stringMatching(UUID) });
  });

  test('rejects a second job for a video that is already being processed', async () => {
    const first = await post('?targetColor=ff0000&threshold=120');
    const second = await post('?targetColor=00ff00&threshold=50');

    expect(first.status).toBe(202);
    expect(second.status).toBe(409);
    expect(second.body.error).toMatch(/already being processed/i);
    expect(runJob).toHaveBeenCalledTimes(1);
  });

  test('allows a new job once the earlier one has finished', async () => {
    const first = await post('?targetColor=ff0000&threshold=120');
    jobs.updateJob(first.body.jobId, { status: 'done', result: '/results/ensantina.mp4.csv' });

    const second = await post('?targetColor=00ff00&threshold=50');

    expect(second.status).toBe(202);
  });

  test('saves the job as processing', async () => {
    const res = await post('?targetColor=FF00aa&threshold=120');

    expect(jobs.getJob(res.body.jobId)).toMatchObject({
      filename: 'ensantina.mp4',
      targetColor: 'FF00aa',
      threshold: 120,
      status: 'processing',
    });
  });

  test('starts the processor with the job details', async () => {
    const res = await post('?targetColor=ff0000&threshold=120');

    expect(runJob).toHaveBeenCalledTimes(1);
    expect(runJob).toHaveBeenCalledWith({
      id: res.body.jobId,
      filename: 'ensantina.mp4',
      targetColor: 'ff0000',
      threshold: 120,
    });
  });

  test('gives every job a different ID', async () => {
    const first = await post('?targetColor=ff0000&threshold=120');
    const second = await post('?targetColor=ff0000&threshold=120');

    expect(first.body.jobId).not.toBe(second.body.jobId);
  });

  test.each([
    ['no query at all', ''],
    ['no threshold', '?targetColor=ff0000'],
    ['no targetColor', '?threshold=120'],
  ])('returns 400 when there is %s', async (_, query) => {
    const res = await post(query);

    expect(res.status).toBe(400);
    expect(res.body).toEqual({ error: 'Missing targetColor or threshold query parameter.' });
    expect(runJob).not.toHaveBeenCalled();
  });

  test.each([
    ['a color name', '?targetColor=red&threshold=120'],
    ['a short hex color', '?targetColor=f00&threshold=120'],
    ['a hex color with #', '?targetColor=%23ff0000&threshold=120'],
    ['a non-hex color', '?targetColor=gg0000&threshold=120'],
    ['a word threshold', '?targetColor=ff0000&threshold=abc'],
    ['a negative threshold', '?targetColor=ff0000&threshold=-5'],
    ['a decimal threshold', '?targetColor=ff0000&threshold=1.5'],
  ])('returns 400 for %s', async (_, query) => {
    const res = await post(query);

    expect(res.status).toBe(400);
    expect(res.body.error).toMatch(/targetColor must be 6 hex digits/);
    expect(runJob).not.toHaveBeenCalled();
  });

  describe('optional region', () => {
    test('saves the region with the job and passes it to the processor', async () => {
      const res = await post('?targetColor=ff0000&threshold=120&region=40,60,300,200');

      expect(res.status).toBe(202);
      expect(jobs.getJob(res.body.jobId).region).toBe('40,60,300,200');
      expect(runJob).toHaveBeenCalledWith({
        id: res.body.jobId,
        filename: 'ensantina.mp4',
        targetColor: 'ff0000',
        threshold: 120,
        region: '40,60,300,200',
      });
    });

    test('stores no region when none is given', async () => {
      const res = await post('?targetColor=ff0000&threshold=120');

      expect(jobs.getJob(res.body.jobId).region).toBeNull();
      expect(runJob.mock.calls[0][0]).not.toHaveProperty('region');
    });

    test('accepts a region starting at 0,0', async () => {
      const res = await post('?targetColor=ff0000&threshold=120&region=0,0,1,1');

      expect(res.status).toBe(202);
    });

    test.each([
      ['an empty region', ''],
      ['three numbers', '1,2,3'],
      ['five numbers', '1,2,3,4,5'],
      ['spaces', '1,%202,3,4'],
      ['a negative number', '-1,2,3,4'],
      ['a decimal', '1.5,2,3,4'],
      ['words', 'a,b,c,d'],
      ['a zero width', '0,0,0,10'],
      ['a zero height', '0,0,10,0'],
      ['a number too big for Java', '0,0,99999999999,10'],
    ])('returns 400 for %s', async (_, region) => {
      const res = await post(`?targetColor=ff0000&threshold=120&region=${region}`);

      expect(res.status).toBe(400);
      expect(res.body.error).toMatch(/region must be x,y,width,height/);
      expect(runJob).not.toHaveBeenCalled();
    });

    test('returns 400 when region is given twice', async () => {
      const res = await post('?targetColor=ff0000&threshold=120&region=0,0,1,1&region=0,0,2,2');

      expect(res.status).toBe(400);
      expect(runJob).not.toHaveBeenCalled();
    });
  });

  test('returns 500 when the video does not exist', async () => {
    const res = await request(app).post('/process/missing.mp4?targetColor=ff0000&threshold=120');

    expect(res.status).toBe(500);
    expect(res.body).toEqual({ error: 'Error starting job' });
    expect(runJob).not.toHaveBeenCalled();
  });

  test('returns 500 for a filename that tries to leave the videos folder', async () => {
    const res = await request(app)
      .post('/process/..%2Fsecret.mp4?targetColor=ff0000&threshold=120');

    expect(res.status).toBe(500);
    expect(runJob).not.toHaveBeenCalled();
  });
});

describe('GET /process/:jobId/status', () => {
  const newJob = (id) => jobs.createJob({
    id, filename: 'ensantina.mp4', targetColor: 'ff0000', threshold: 120,
  });

  test('reports processing while the job is running', async () => {
    newJob('status-processing');

    const res = await request(app).get('/process/status-processing/status');

    expect(res.status).toBe(200);
    expect(res.body).toEqual({ status: 'processing', progress: null });
  });

  test('reports how far along a processing job is', async () => {
    newJob('status-progress');
    jobs.updateProgress('status-progress', 37);

    const res = await request(app).get('/process/status-progress/status');

    expect(res.body).toEqual({ status: 'processing', progress: 37 });
  });

  test('reports queued while the job waits for a free slot', async () => {
    newJob('status-queued');
    jobs.updateJob('status-queued', { status: 'queued' });

    const res = await request(app).get('/process/status-queued/status');

    expect(res.status).toBe(200);
    expect(res.body).toEqual({ status: 'queued' });
  });

  test('reports done with the result link', async () => {
    newJob('status-done');
    jobs.updateJob('status-done', { status: 'done', result: '/results/ensantina.mp4.csv' });

    const res = await request(app).get('/process/status-done/status');

    expect(res.status).toBe(200);
    expect(res.body).toEqual({ status: 'done', result: '/results/ensantina.mp4.csv' });
  });

  test('reports error with the error message', async () => {
    newJob('status-error');
    jobs.updateJob('status-error', { status: 'error', error: 'Error processing video: boom' });

    const res = await request(app).get('/process/status-error/status');

    expect(res.status).toBe(200);
    expect(res.body).toEqual({ status: 'error', error: 'Error processing video: boom' });
  });

  test('returns 404 for an unknown job ID', async () => {
    const res = await request(app).get('/process/not-a-real-id/status');

    expect(res.status).toBe(404);
    expect(res.body).toEqual({ error: 'Job ID not found' });
  });

  test('a job started through POST can be looked up', async () => {
    const started = await request(app)
      .post('/process/ensantina.mp4?targetColor=ff0000&threshold=120');

    const res = await request(app).get(`/process/${started.body.jobId}/status`);

    expect(res.body).toEqual({ status: 'processing', progress: null });
  });
});
