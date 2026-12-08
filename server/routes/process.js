import { Router } from 'express';
import { access } from 'fs/promises';
import path from 'path';
import { v4 as uuidv4 } from 'uuid';
import { config } from '../config.js';
import { isSafeFilename, isValidColor, isValidThreshold, isValidBox, isValidClasses, isValidConfidence, isValidLine } from '../lib/validate.js';
import { runJob } from '../lib/jobRunner.js';
import { isEnabled } from '../lib/features.js';
import { getMode } from '../lib/modes.js';

/** The modes that TrackingApp can run today; keep in step with the processor's --mode values. */
const RUNNABLE_MODES = new Set(['color', 'click', 'motion', 'faces', 'objects', 'animals', 'cars']);

/**
 * Creates the process router wired to a specific job store.
 *
 * @param {{ saveJob, getJob, updateJob }} store
 * @param {{ maxConcurrent?: number, spawnFn?: Function, isEnabledFn?: Function, getModeFn?: Function }} [opts]
 *   maxConcurrent overrides the concurrent-job cap (default: config value);
 *   spawnFn is passed to runJob so tests can run without Java;
 *   isEnabledFn and getModeFn are injectable for tests.
 * @returns {import('express').Router}
 */
export function createProcessRouter(store, {
  maxConcurrent = config.maxConcurrentJobs,
  spawnFn,
  isEnabledFn = isEnabled,
  getModeFn = getMode,
} = {}) {
  const router = Router();
  let activeJobs = 0;

  /**
   * POST /process/:filename
   *
   * Without `mode`: behaves exactly as before — `targetColor` and `threshold` are required.
   * With `mode`: requires the `modes` feature flag; validates mode-specific params:
   *   - mode=color:  targetColor, threshold (same as no-mode)
   *   - mode=click:  box (x,y,w,h integers with positive w and h)
   *
   * @returns
   *   202 — `{ jobId: "<uuid>" }`
   *   400 — validation failure
   *   404 — video not found
   *   429 — too many concurrent jobs
   *   500 — unexpected failure
   */
  router.post('/process/:filename', async (req, res) => {
    const { filename } = req.params;
    const { targetColor, threshold, mode, box, classes, confidence, line } = req.query;

    // A request with mode requires the `modes` feature flag.
    if (mode) {
      if (!isEnabledFn('modes')) {
        return res.status(400).json({ error: 'modes feature is not enabled' });
      }
      if (!getModeFn(mode)) {
        return res.status(400).json({ error: `Unknown mode: ${mode}` });
      }
      // The catalog also lists modes whose processor support is still being built (none today). A job
      // for one of those would start and then fail, so refuse it up front.
      if (!RUNNABLE_MODES.has(mode)) {
        return res.status(400).json({ error: `Mode "${mode}" is not available yet.` });
      }
    }

    if (!isSafeFilename(filename)) {
      return res.status(400).json({ error: 'Invalid filename.' });
    }

    // Mode-specific param validation
    if (mode === 'click') {
      if (!box) {
        return res.status(400).json({ error: 'The click mode requires the box query parameter (x,y,w,h).' });
      }
      if (!isValidBox(box)) {
        return res.status(400).json({ error: 'Invalid box: must be x,y,w,h integers with positive w and h.' });
      }
    } else if (mode === 'objects') {
      if (classes !== undefined && !isValidClasses(classes)) {
        return res.status(400).json({ error: 'Invalid classes: must be a comma-separated list of COCO class names (letters, digits, spaces and hyphens only).' });
      }
      if (confidence !== undefined && !isValidConfidence(confidence)) {
        return res.status(400).json({ error: 'Invalid confidence: must be a number greater than 0 and at most 1.' });
      }
    } else if (mode === 'animals') {
      if (confidence !== undefined && !isValidConfidence(confidence)) {
        return res.status(400).json({ error: 'Invalid confidence: must be a number greater than 0 and at most 1.' });
      }
    } else if (mode === 'cars') {
      if (confidence !== undefined && !isValidConfidence(confidence)) {
        return res.status(400).json({ error: 'Invalid confidence: must be a number greater than 0 and at most 1.' });
      }
      if (line !== undefined && !isValidLine(line)) {
        return res.status(400).json({ error: 'Invalid line: must be x1,y1,x2,y2 whole numbers with two different points.' });
      }
    } else if (mode === 'motion' || mode === 'faces') {
      // These modes have no settings. A color or box sent with them is simply not used.
    } else {
      // color mode (explicit or implicit) and no-mode: needs targetColor and threshold
      if (!targetColor || !threshold) {
        return res.status(400).json({ error: 'Missing targetColor or threshold query parameter.' });
      }
      if (!isValidColor(targetColor) || !isValidThreshold(threshold)) {
        return res.status(400).json({
          error: 'Invalid targetColor (RRGGBB hex) or threshold (whole number 0–441).',
        });
      }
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

      // Modes use TrackingApp and write two output files; no-mode uses VideoSummaryApp.
      const outputPath = mode
        ? path.join(config.resultsDir, `${jobId}.tracks.csv`)
        : path.join(config.resultsDir, `${jobId}.csv`);
      const summaryPath = mode
        ? path.join(config.resultsDir, `${jobId}.summary.json`)
        : undefined;
      const annotatedPath = mode
        ? path.join(config.resultsDir, `${jobId}.annotated.mp4`)
        : undefined;

      await store.saveJob({
        jobId,
        status: 'processing',
        filename,
        ...(mode ? { mode } : {}),
        ...(targetColor ? { targetColor } : {}),
        ...(threshold ? { threshold } : {}),
        sessionId: req.sessionId,
        createdAt: new Date().toISOString(),
      });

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
        summaryPath,
        annotatedPath,
        targetColor,
        threshold,
        mode,
        box,
        classes,
        confidence,
        line,
        updateJob: updateJobTracked,
        ...(spawnFn && { spawnFn }),
      });

      res.status(202).json({ jobId });
    } catch (err) {
      releaseSlot();
      res.status(500).json({ error: 'Error starting job' });
    }
  });

  /**
   * GET /process/:jobId/status
   *
   * Returns the current state of a job. Only the session that started the job can read it.
   *
   * @returns
   *   200 — `{ status: "processing" }` / `{ status: "done", result }` / `{ status: "error", error }`
   *   404 — job not found or belongs to another session
   *   500 — unexpected failure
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
