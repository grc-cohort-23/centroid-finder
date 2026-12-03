import { Router } from 'express';
import { access } from 'fs/promises';
import path from 'path';
import { v4 as uuidv4 } from 'uuid';
import { config } from '../config.js';
import { isSafeFilename, isValidColor, isValidThreshold } from '../lib/validate.js';
import { runJob } from '../lib/jobRunner.js';

/**
 * Creates the process router wired to a specific job store.
 *
 * @param {{ saveJob, getJob, updateJob }} store
 * @param {{ maxConcurrent?: number, spawnFn?: Function }} [opts]
 *   maxConcurrent overrides the concurrent-job cap (default: config value);
 *   spawnFn is passed to runJob so tests can run without Java.
 * @returns {import('express').Router}
 */
export function createProcessRouter(store, { maxConcurrent = config.maxConcurrentJobs, spawnFn } = {}) {
  const router = Router();
  let activeJobs = 0;

  /**
   * POST /process/:filename?targetColor=RRGGBB&threshold=N
   *
   * Validates the request, creates a job record with status `"processing"`,
   * starts the Java processor as a detached background process, and returns 202.
   *
   * @param {import('express').Request}  req
   * @param {import('express').Response} res
   * @returns {Promise<void>}
   *   202 — `{ jobId: "<uuid>" }`
   *   400 — `{ error: "..." }` for missing or invalid query params / filename
   *   404 — `{ error: "Video not found" }` if the file does not exist
   *   500 — `{ error: "Error starting job" }` on unexpected failure
   */
  router.post('/process/:filename', async (req, res) => {
    const { filename } = req.params;
    const { targetColor, threshold } = req.query;

    if (!targetColor || !threshold) {
      return res.status(400).json({ error: 'Missing targetColor or threshold query parameter.' });
    }
    if (!isSafeFilename(filename) || !isValidColor(targetColor) || !isValidThreshold(threshold)) {
      return res.status(400).json({
        error: 'Invalid filename, targetColor (RRGGBB hex) or threshold (whole number).',
      });
    }

    const videoPath = path.join(config.videosDir, filename);
    try {
      await access(videoPath);
    } catch {
      return res.status(404).json({ error: 'Video not found' });
    }

    // Check and reserve the slot with no `await` in between, so two requests
    // arriving together cannot both pass the check and exceed the cap.
    if (activeJobs >= maxConcurrent) {
      return res.status(429).json({ error: 'Too many jobs running, try again shortly' });
    }
    activeJobs++;
    let slotReleased = false;
    function releaseSlot() {
      if (slotReleased) return;
      slotReleased = true;
      activeJobs--;
    }

    try {
      const jobId = uuidv4();
      const outputPath = path.join(config.resultsDir, `${jobId}.csv`);

      await store.saveJob({
        jobId,
        status: 'processing',
        video: filename,
        targetColor,
        threshold,
        sessionId: req.sessionId,
        createdAt: new Date().toISOString(),
      });

      // Wrap updateJob so the slot is freed when the job reaches a final status,
      // even if the store write itself fails.
      async function updateJobTracked(id, changes) {
        try {
          return await store.updateJob(id, changes);
        } finally {
          if (changes.status === 'done' || changes.status === 'error') releaseSlot();
        }
      }

      runJob({
        jobId,
        jarPath: config.jarPath,
        videoPath,
        outputPath,
        targetColor,
        threshold,
        updateJob: updateJobTracked,
        ...(spawnFn && { spawnFn }),
      });

      res.status(202).json({ jobId });
    } catch (err) {
      // saveJob or a synchronous spawn failure: no job is running, so give the slot back.
      releaseSlot();
      res.status(500).json({ error: 'Error starting job' });
    }
  });

  /**
   * GET /process/:jobId/status
   *
   * Returns the current state of a job created by POST /process.
   * Only the session that started the job can read it; anyone else gets the
   * same 404 as an unknown id, so job ids do not leak.
   *
   * @param {import('express').Request}  req
   * @param {import('express').Response} res
   * @returns {Promise<void>}
   *   200 — `{ status: "processing" }` / `{ status: "done", result }` / `{ status: "error", error }`
   *   404 — `{ error: "Job ID not found" }` if the jobId is unknown
   *   500 — `{ error: "Error fetching job status" }` on unexpected failure
   */
  router.get('/process/:jobId/status', async (req, res) => {
    try {
      const job = await store.getJob(req.params.jobId);
      if (!job || job.sessionId !== req.sessionId) return res.status(404).json({ error: 'Job ID not found' });

      if (job.status === 'done') return res.json({ status: 'done', result: job.result });
      if (job.status === 'error') return res.json({ status: 'error', error: job.error });
      res.json({ status: 'processing' });
    } catch (err) {
      res.status(500).json({ error: 'Error fetching job status' });
    }
  });

  return router;
}
