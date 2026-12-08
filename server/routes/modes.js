import { Router } from 'express';
import { isEnabled } from '../lib/features.js';
import { getModes } from '../lib/modes.js';

/**
 * @param {{ isEnabledFn?: (name: string) => boolean }} [opts]
 */
export function createModesRouter({ isEnabledFn = isEnabled } = {}) {
  const router = Router();

  /**
   * GET /api/modes
   *
   * Returns the full mode catalog. Hidden behind the `modes` feature flag.
   *
   * 200 — array of mode objects
   * 404 — when the `modes` flag is not set
   */
  router.get('/api/modes', (req, res) => {
    if (!isEnabledFn('modes')) return res.status(404).json({ error: 'Not found' });
    res.json(getModes());
  });

  return router;
}
