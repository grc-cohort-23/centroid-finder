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
   * Returns the signed-in user's jobs, newest first, capped at 100.
   * Guests receive a 401.
   *
   * @param {import('express').Request}  req
   * @param {import('express').Response} res
   * @returns {Promise<void>}
   *   200 — array of JobSummary objects (may be empty)
   *   401 — `{ "error": "Sign in to see saved jobs" }` for guests
   *   500 — `{ "error": "Error fetching jobs" }` on unexpected failure
   */
  router.get('/api/jobs', async (req, res) => {
    if (!req.user) {
      return res.status(401).json({ error: 'Sign in to see saved jobs' });
    }
    try {
      const jobs = await store.listJobs({ userId: req.user.id, limit: 100 });
      res.json(jobs);
    } catch {
      res.status(500).json({ error: 'Error fetching jobs' });
    }
  });

  return router;
}
