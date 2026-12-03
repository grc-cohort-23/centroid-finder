import { Router } from 'express';

/**
 * Creates the jobs router wired to a specific job store.
 *
 * @param {{ listJobs: Function }} store
 * @returns {import('express').Router}
 */
export function createJobsRouter(store) {
  const router = Router();

  /**
   * GET /api/jobs
   *
   * Returns the jobs started from this browser session (the `sid` cookie),
   * newest first, capped at 100. A new visitor gets an empty array.
   *
   * @param {import('express').Request}  req
   * @param {import('express').Response} res
   * @returns {Promise<void>}
   *   200 — array of the session's jobs (may be empty)
   *   500 — `{ "error": "Error fetching jobs" }` on unexpected failure
   */
  router.get('/api/jobs', async (req, res) => {
    try {
      const jobs = await store.listJobs({ sessionId: req.sessionId, limit: 100 });
      res.json(jobs);
    } catch {
      res.status(500).json({ error: 'Error fetching jobs' });
    }
  });

  return router;
}
