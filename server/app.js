/**
 * Express application factory.
 * Mounts static directories for videos and results, then wires up route modules.
 * Import this in index.js (production) or tests (supertest).
 *
 * Pass a `store` to override the job store (useful in tests with an in-memory fake).
 * The default is a file-backed store pointing at config.jobsDir.
 */
import { existsSync } from 'fs';
import path from 'path';
import express from 'express';
import { config } from './config.js';
import { createFileJobStore } from './lib/jobStore.js';
import { createSessionMiddleware } from './lib/session.js';
import videosRouter from './routes/videos.js';
import thumbnailRouter from './routes/thumbnail.js';
import { createProcessRouter } from './routes/process.js';
import uploadRouter from './routes/upload.js';
import { createJobsRouter } from './routes/jobs.js';
import { createMetadataRouter } from './routes/metadata.js';
import { createModesRouter } from './routes/modes.js';
import { createFinishedJobsRouter } from './routes/finishedJobs.js';

/**
 * @param {{ store?: object }} [opts]
 * @returns {import('express').Express}
 */
export function createApp({ store } = {}) {
  const jobStore = store || createFileJobStore({ jobsDir: config.jobsDir });
  const app = express();

  app.use(express.json());
  app.use('/videos', express.static(config.videosDir));
  // Return 404 JSON for a /videos/<name> path that the static handler did not serve.
  // Without this, the SPA fallback below catches unknown video paths and returns HTML,
  // which confuses <video> elements and fetch() callers expecting JSON errors.
  // Only paths with a file name are caught: the app's own page lives at /videos (the Video
  // Chooser), so /videos and /videos/ must still fall through to the SPA fallback.
  app.use('/videos/:filename', (req, res) => res.status(404).json({ error: 'Video not found' }));
  app.use('/results', express.static(config.resultsDir));

  // Give every browser an anonymous `sid` cookie so jobs can be kept per session.
  app.use(createSessionMiddleware({ secure: config.secureCookies }));

  app.use(videosRouter);
  app.use(thumbnailRouter);
  app.use(createProcessRouter(jobStore));
  app.use(uploadRouter);
  app.use(createJobsRouter(jobStore));
  app.use(createMetadataRouter());
  app.use(createModesRouter());
  app.use(createFinishedJobsRouter(jobStore));

  // Serve the pre-built React frontend when frontend-dist/ exists (Docker deployment).
  // All routes not matched by the API above fall through to index.html so the
  // React Router can handle client-side navigation.
  if (existsSync(config.frontendDist)) {
    app.use(express.static(config.frontendDist));
    // Express 5 needs a named wildcard: a bare '*' throws at startup.
    app.get('/{*splat}', (req, res) => {
      res.sendFile(path.join(config.frontendDist, 'index.html'));
    });
  }

  return app;
}

export default createApp();
