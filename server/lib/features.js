/**
 * Feature-flag helper.
 *
 * Flags are read from the `FEATURES` environment variable as a comma-separated
 * list, e.g. `FEATURES=modes,depth3d`. Whitespace around names is ignored and
 * names are compared case-insensitively.
 *
 * Usage:
 *   import { isEnabled } from './lib/features.js';
 *   if (isEnabled('modes')) { ... }
 */

// Loads the repo-root .env first (config.js does it on import), so FEATURES set there is
// seen when the flags are read below. Without this import the order of imports decides.
import '../config.js';

/**
 * Parses a comma-separated feature-flag string into a Set of lowercase names.
 *
 * @param {string} [raw] - The raw env string, e.g. `"modes, depth3d"`.
 * @returns {Set<string>}
 */
export function parseFeatureFlags(raw) {
  if (!raw || typeof raw !== 'string') return new Set();
  return new Set(
    raw.split(',').map((f) => f.trim().toLowerCase()).filter(Boolean)
  );
}

const _enabled = parseFeatureFlags(process.env.FEATURES);

/**
 * Returns true when the named feature flag is present in `FEATURES`.
 *
 * @param {string} name - Flag name, case-insensitive.
 * @returns {boolean}
 */
export function isEnabled(name) {
  return _enabled.has(String(name).trim().toLowerCase());
}
