/**
 * Express application factory.
 * Mounts static directories for videos and results, then wires up route modules.
 * Import this in index.js (production) or tests (supertest).
 *
 * Pass a `store` to override the job store (useful in tests with an in-memory fake).
 * The default is a file-backed store pointing at config.jobsDir.
 */
import express from 'express';
import { config } from './config.js';
import { createFileJobStore } from './lib/jobStore.js';
import { createOptionalAuth } from './lib/auth.js';
import videosRouter from './routes/videos.js';
import thumbnailRouter from './routes/thumbnail.js';
import { createProcessRouter } from './routes/process.js';
import uploadRouter from './routes/upload.js';
import { createJobsRouter } from './routes/jobs.js';
import { createMetadataRouter } from './routes/metadata.js';

/**
 * @param {{ store?: object, verifyToken?: Function }} [opts]
 * @returns {import('express').Express}
 */
export function createApp({ store, verifyToken } = {}) {
  const jobStore = store || createFileJobStore({ jobsDir: config.jobsDir });
  const app = express();

  app.use(express.json());
  app.use('/videos', express.static(config.videosDir));
  app.use('/results', express.static(config.resultsDir));

  // Always mount auth so req.user is available on every route.
  // When no verifyToken is provided, every request is treated as a guest.
  const noVerify = async () => { throw new Error('no verifyToken configured'); };
  app.use(createOptionalAuth({ verifyToken: verifyToken || noVerify }));

  app.use(videosRouter);
  app.use(thumbnailRouter);
  app.use(createProcessRouter(jobStore));
  app.use(uploadRouter);
  app.use(createJobsRouter(jobStore));
  app.use(createMetadataRouter());

  return app;
}

export default createApp();
