/**
 * Centralised configuration.
 * Reads .env from the repo root and resolves every path relative to it so
 * callers never need to know where the repo root is.
 *
 * @property {number|string} port      - HTTP port (default 3000)
 * @property {string}        videosDir - Absolute path to the video input directory
 * @property {string}        resultsDir - Absolute path to the CSV output directory
 * @property {string}        jobsDir   - Absolute path to the per-job JSON state directory
 * @property {string}        jarPath   - Absolute path to the processor JAR
 * @property {string}        frontendDist - Absolute path to the built React app (Docker only)
 */
import dotenv from 'dotenv';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');

dotenv.config({ path: path.join(root, '.env') });

const fromRoot = (p) => path.resolve(root, p);

export const config = {
  port: process.env.PORT || 3000,
  videosDir: fromRoot(process.env.VIDEOS_DIR || 'videos'),
  resultsDir: fromRoot(process.env.RESULTS_DIR || 'results'),
  jobsDir: fromRoot(process.env.JOBS_DIR || 'jobs'),
  jarPath: fromRoot(process.env.JAR_PATH || 'processor/target/videoprocessor.jar'),
  // Pre-built React app, copied in by the Dockerfile. Served only when this folder exists.
  frontendDist: fromRoot(process.env.FRONTEND_DIST || 'frontend-dist'),
  maxUploadMb: Number(process.env.MAX_UPLOAD_MB) || 200,
  maxConcurrentJobs: Number(process.env.MAX_CONCURRENT_JOBS) || 2,
  jobTimeoutMinutes: Number(process.env.JOB_TIMEOUT_MINUTES) || 3,
  // The session cookie is only marked Secure in production (it needs HTTPS).
  secureCookies: process.env.NODE_ENV === 'production',
};
