const express = require('express');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const config = require('../config');
const jobs = require('../jobs');
const { runJob } = require('../runner');

const router = express.Router();

const HEX_COLOR = /^[0-9a-fA-F]{6}$/;
const WHOLE_NUMBER = /^\d+$/;
const REGION = /^\d+,\d+,\d+,\d+$/;
const MAX_INT = 2 ** 31 - 1; // Java's Integer.MAX_VALUE

// True if `text` is "x,y,width,height" in a form the Java app accepts:
// whole numbers that fit in a Java int, with a width and height of at least 1.
function isValidRegion(text) {
  if (!REGION.test(text)) return false;
  const numbers = text.split(',').map(Number);
  const [, , width, height] = numbers;
  return numbers.every((n) => n <= MAX_INT) && width > 0 && height > 0;
}

// POST /process/:filename?targetColor=ff0000&threshold=120[&region=x,y,width,height]
//   -> 202 { jobId }
// `region` is optional. With it, the processor only looks inside that rectangle
// (in video pixels); without it, it looks at the whole frame.
router.post('/process/:filename', (req, res) => {
  const { filename } = req.params;
  const { targetColor, threshold, region } = req.query;

  // 1. Both query parameters are required.
  if (!targetColor || !threshold) {
    return res.status(400).json({ error: 'Missing targetColor or threshold query parameter.' });
  }

  // 2. They must also be in the format the Java app accepts.
  if (!HEX_COLOR.test(targetColor) || !WHOLE_NUMBER.test(threshold)) {
    return res.status(400).json({
      error: 'targetColor must be 6 hex digits (e.g. ff0000) and threshold a whole number (e.g. 120).',
    });
  }

  // 2b. The region is optional, but must be well formed when given.
  if (region !== undefined && (typeof region !== 'string' || !isValidRegion(region))) {
    return res.status(400).json({
      error: 'region must be x,y,width,height in whole pixels with a width and height of at least 1 (e.g. 40,60,300,200).',
    });
  }

  try {
    // 3. The video must be a real file inside the videos folder.
    if (path.basename(filename) !== filename) {
      throw new Error('filename contains a path');
    }
    if (!fs.existsSync(path.join(config.VIDEO_DIR, filename))) {
      throw new Error(`video not found: ${filename}`);
    }

    // 3b. One job per video at a time: both would write the same result file.
    if (jobs.hasActiveJob(filename)) {
      return res.status(409).json({ error: 'This video is already being processed. Wait for it to finish.' });
    }

    // 4. Save the job, start Java in the background, and answer right away.
    const job = {
      id: crypto.randomUUID(),
      filename,
      targetColor,
      threshold: Number(threshold),
      ...(region !== undefined && { region }),
    };
    jobs.createJob(job);
    runJob(job);

    res.status(202).json({ jobId: job.id });
  } catch (err) {
    console.error(`Could not start job for "${filename}":`, err.message);
    res.status(500).json({ error: 'Error starting job' });
  }
});

// GET /process/:jobId/status -> { status, progress } | { status: 'queued' } | { status, result } | { status, error }
router.get('/process/:jobId/status', (req, res) => {
  try {
    const job = jobs.getJob(req.params.jobId);

    if (!job) {
      return res.status(404).json({ error: 'Job ID not found' });
    }

    // Only include the field that matches the status, as the spec shows.
    if (job.status === 'done') {
      return res.json({ status: 'done', result: job.result });
    }
    if (job.status === 'error') {
      return res.json({ status: 'error', error: job.error });
    }
    // Waiting for a free slot: MAX_CONCURRENT_JOBS videos are already running.
    if (job.status === 'queued') {
      return res.json({ status: 'queued' });
    }
    // progress is null until the processor reports its first percent.
    res.json({ status: 'processing', progress: job.progress });
  } catch (err) {
    console.error('Error fetching job status:', err.message);
    res.status(500).json({ error: 'Error fetching job status' });
  }
});

module.exports = router;
