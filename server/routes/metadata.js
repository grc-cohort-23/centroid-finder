import { Router } from 'express';
import path from 'path';
import { access } from 'fs/promises';
import { config } from '../config.js';
import { isSafeFilename } from '../lib/validate.js';
import { probeVideo } from '../lib/probe.js';

/**
 * Creates the metadata router. The injectable `probeVideoFn` replaces the real
 * ffprobe call in tests so no ffprobe binary is needed.
 *
 * @param {{ probeVideoFn?: Function }} [opts]
 * @returns {import('express').Router}
 */
export function createMetadataRouter({ probeVideoFn = probeVideo } = {}) {
  const router = Router();

  /**
   * GET /api/videos/:filename/metadata
   *
   * Returns VideoMetadata for the named video file.
   *
   * @param {import('express').Request}  req
   * @param {import('express').Response} res
   * @returns {Promise<void>}
   *   200 — VideoMetadata object
   *   400 — `{ "error": "Invalid filename" }` for bad names
   *   404 — `{ "error": "Video not found" }` if the file does not exist
   *   500 — `{ "error": "Could not read video metadata" }` when ffprobe fails
   */
  router.get('/api/videos/:filename/metadata', async (req, res) => {
    const { filename } = req.params;
    if (!isSafeFilename(filename)) {
      return res.status(400).json({ error: 'Invalid filename' });
    }
    const filePath = path.join(config.videosDir, filename);
    try {
      await access(filePath);
    } catch {
      return res.status(404).json({ error: 'Video not found' });
    }
    try {
      const metadata = await probeVideoFn(filePath);
      res.json(metadata);
    } catch {
      res.status(500).json({ error: 'Could not read video metadata' });
    }
  });

  return router;
}
