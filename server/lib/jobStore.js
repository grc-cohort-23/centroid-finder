import { readFile, readdir, writeFile, rename } from 'fs/promises';
import path from 'path';
import { isUuid } from './validate.js';

/**
 * Creates a file-backed job store. Each job is a JSON file in `jobsDir`,
 * written atomically via a write-then-rename pattern so a concurrent reader
 * never sees a partially-written file.
 *
 * @param {{ jobsDir: string }} opts
 * @returns {{ saveJob, getJob, updateJob, listJobs }}
 */
export function createFileJobStore({ jobsDir }) {
  const jobPath = (jobId) => path.join(jobsDir, `${jobId}.json`);

  /**
   * Persists a job record to disk atomically.
   *
   * @param {{ jobId: string, status: string, [key: string]: any }} job
   * @returns {Promise<void>}
   */
  async function saveJob(job) {
    const tmp = `${jobPath(job.jobId)}.tmp`;
    await writeFile(tmp, JSON.stringify(job, null, 2));
    await rename(tmp, jobPath(job.jobId));
  }

  /**
   * Reads a job record from disk.
   * Returns `null` for an invalid jobId or a file that does not exist.
   *
   * @param {string} jobId
   * @returns {Promise<object|null>}
   */
  async function getJob(jobId) {
    if (!isUuid(jobId)) return null;
    try {
      return JSON.parse(await readFile(jobPath(jobId), 'utf8'));
    } catch (err) {
      if (err.code === 'ENOENT') return null;
      throw err;
    }
  }

  /**
   * Merges `changes` into an existing job record and saves it.
   * No-ops silently if the job does not exist.
   *
   * @param {string} jobId
   * @param {object} changes
   * @returns {Promise<void>}
   */
  async function updateJob(jobId, changes) {
    const job = await getJob(jobId);
    if (!job) return;
    await saveJob({ ...job, ...changes });
  }

  /**
   * Lists jobs, newest first.
   *
   * When `sessionId` is given, only that session's jobs are returned. Old job
   * files saved without a `sessionId` match no session.
   *
   * @param {{ sessionId?: string, limit?: number }} [opts]
   * @returns {Promise<object[]>}
   */
  async function listJobs({ sessionId, limit = 100 } = {}) {
    let files;
    try {
      files = await readdir(jobsDir);
    } catch {
      return [];
    }
    const jobs = [];
    for (const f of files) {
      if (!f.endsWith('.json')) continue;
      try {
        const job = JSON.parse(await readFile(path.join(jobsDir, f), 'utf8'));
        if (sessionId === undefined || job.sessionId === sessionId) {
          jobs.push(job);
        }
      } catch {
        // skip corrupted or partially-written files
      }
    }
    jobs.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return jobs.slice(0, limit);
  }

  /**
   * Finds every job with `status: "processing"` and marks it as errored.
   * Called once on server startup so jobs orphaned by a restart do not stay stuck.
   *
   * @returns {Promise<void>}
   */
  async function markStuckJobsAsError() {
    let files;
    try {
      files = await readdir(jobsDir);
    } catch {
      return;
    }
    for (const f of files) {
      if (!f.endsWith('.json')) continue;
      try {
        const job = JSON.parse(await readFile(path.join(jobsDir, f), 'utf8'));
        if (job.status === 'processing') {
          await saveJob({
            ...job,
            status: 'error',
            error: 'The server restarted while this video was processing.',
          });
        }
      } catch {
        // skip corrupted files
      }
    }
  }

  return { saveJob, getJob, updateJob, listJobs, markStuckJobsAsError };
}
