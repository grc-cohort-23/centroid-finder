import { Router } from 'express';
import multer from 'multer';
import { access, rename, unlink, writeFile } from 'fs/promises';
import path from 'path';
import { v4 as uuidv4 } from 'uuid';
import { config } from '../config.js';
import { isEnabled } from '../lib/features.js';
import { getMode } from '../lib/modes.js';
import { isSafeFilename } from '../lib/validate.js';
import { parseTracksCsv, parseSummaryJson, checkConsistency } from '../lib/finishedJob.js';

/** Largest tracks CSV accepted (a long video at 10 fps with many tracks is a few MB). */
const MAX_TRACKS_BYTES = 20 * 1024 * 1024;
/** Largest summary JSON accepted. */
const MAX_SUMMARY_BYTES = 1024 * 1024;

/**
 * Writes `content` to `finalPath` through a temporary name so a reader of `results/` never sees
 * half a file (same idea as `saveJob` in jobStore).
 *
 * @param {string} finalPath
 * @param {string|Buffer} content
 * @returns {Promise<void>}
 */
async function writeAtomically(finalPath, content) {
  const tmp = `${finalPath}.tmp`;
  await writeFile(tmp, content);
  await rename(tmp, finalPath);
}

/**
 * Creates the router for jobs that finished in the browser (M2-F3).
 *
 * The browser runs a detector itself (WebGPU) and uploads the two files `TrackingApp` would have
 * written. The server checks them, stores them under a new job id in `results/`, and saves a job
 * that is already `done`, so the Jobs page, the results list and the results player treat it like
 * any other job.
 *
 * @param {{ saveJob: Function }} store
 * @param {{ isEnabledFn?: Function, getModeFn?: Function }} [opts] - injectable for tests
 * @returns {import('express').Router}
 */
export function createFinishedJobsRouter(store, { isEnabledFn = isEnabled, getModeFn = getMode } = {}) {
  const router = Router();

  const upload = multer({
    storage: multer.memoryStorage(),
    limits: { fileSize: MAX_TRACKS_BYTES, files: 2, fields: 4, fieldSize: 1024 },
  }).fields([{ name: 'tracks', maxCount: 1 }, { name: 'summary', maxCount: 1 }]);

  /**
   * POST /api/jobs/finished
   *
   * `multipart/form-data` with the text fields `filename` (a video that is in the videos folder,
   * the one the browser analysed) and `mode` (a catalog mode id), and the files `tracks` (the
   * tracks CSV) and `summary` (the summary JSON), both in the format of
   * `docs/planning/tracksFormat.md`. Hidden (404) while the `modes` feature flag is off.
   *
   * @returns
   *   201 — `{ jobId, status: "done", result: { tracks, summary, annotated: null } }`, the same
   *         result shape a server job has
   *   400 — a field or file is missing or does not pass validation (the message says which)
   *   404 — flag off, or the video is not in the videos folder
   *   413 — a file is over the size limit
   *   500 — the files could not be saved
   */
  router.post('/api/jobs/finished', (req, res) => {
    if (!isEnabledFn('modes')) return res.status(404).json({ error: 'Not found' });

    upload(req, res, async (err) => {
      if (err) {
        if (err.code === 'LIMIT_FILE_SIZE') return res.status(413).json({ error: 'File too large' });
        return res.status(400).json({ error: `Invalid upload: ${err.message}` });
      }

      const { filename, mode } = req.body || {};
      const tracksFile = req.files?.tracks?.[0];
      const summaryFile = req.files?.summary?.[0];

      if (typeof filename !== 'string' || !isSafeFilename(filename)) {
        return res.status(400).json({ error: 'Invalid or missing filename.' });
      }
      if (typeof mode !== 'string' || !getModeFn(mode)) {
        return res.status(400).json({ error: `Unknown or missing mode: ${mode}` });
      }
      if (!tracksFile || !summaryFile) {
        return res.status(400).json({ error: 'Both the tracks and the summary file are required.' });
      }
      if (summaryFile.size > MAX_SUMMARY_BYTES) {
        return res.status(413).json({ error: 'File too large' });
      }

      const tracks = parseTracksCsv(tracksFile.buffer.toString('utf8'));
      if (!tracks.ok) return res.status(400).json({ error: tracks.error });
      const summary = parseSummaryJson(summaryFile.buffer.toString('utf8'), mode);
      if (!summary.ok) return res.status(400).json({ error: summary.error });
      const consistent = checkConsistency(tracks.rows, summary.summary);
      if (!consistent.ok) return res.status(400).json({ error: consistent.error });

      try {
        await access(path.join(config.videosDir, filename));
      } catch {
        return res.status(404).json({ error: 'Video not found' });
      }

      const jobId = uuidv4();
      const tracksPath = path.join(config.resultsDir, `${jobId}.tracks.csv`);
      const summaryPath = path.join(config.resultsDir, `${jobId}.summary.json`);
      const result = {
        tracks: `/results/${jobId}.tracks.csv`,
        summary: `/results/${jobId}.summary.json`,
        annotated: null,
      };
      try {
        await writeAtomically(tracksPath, tracksFile.buffer);
        await writeAtomically(summaryPath, summaryFile.buffer);
        // The job is saved last: a job that exists always has its files.
        await store.saveJob({
          jobId,
          status: 'done',
          filename,
          mode,
          source: 'browser',
          result,
          sessionId: req.sessionId,
          createdAt: new Date().toISOString(),
        });
      } catch {
        await Promise.all([tracksPath, summaryPath].map((p) => unlink(p).catch(() => {})));
        return res.status(500).json({ error: 'Error saving the finished job' });
      }
      res.status(201).json({ jobId, status: 'done', result });
    });
  });

  return router;
}
