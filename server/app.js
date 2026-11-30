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
import videosRouter from './routes/videos.js';
import thumbnailRouter from './routes/thumbnail.js';
import { createProcessRouter } from './routes/process.js';
import uploadRouter from './routes/upload.js';

/**
 * @param {{ store?: object }} [opts]
 * @returns {import('express').Express}
 */
export function createApp({ store } = {}) {
  const jobStore = store || createFileJobStore({ jobsDir: config.jobsDir });
  const app = express();

  app.use(express.json());
  app.use('/videos', express.static(config.videosDir));
  app.use('/results', express.static(config.resultsDir));

  app.use(videosRouter);
  app.use(thumbnailRouter);
  app.use(createProcessRouter(jobStore));
  app.use(uploadRouter);

  return app;
}

export default createApp();
