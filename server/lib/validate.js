import path from 'path';

export const VIDEO_EXTENSIONS = ['.mp4', '.mov', '.avi', '.mkv', '.webm'];

/**
 * Returns true only if `name` is a plain filename with no path separators,
 * directory-traversal sequences, leading dots, or non-video extensions.
 * Guards against inputs like `../../etc/passwd` and `.env`.
 *
 * @param {unknown} name
 * @returns {boolean}
 */
export function isSafeFilename(name) {
  if (
    typeof name !== 'string' ||
    name.length === 0 ||
    /[\\/]/.test(name) ||
    name === '.' ||
    name === '..' ||
    name !== path.basename(name) ||
    name.startsWith('.')
  ) {
    return false;
  }
  return VIDEO_EXTENSIONS.includes(path.extname(name).toLowerCase());
}

/**
 * Returns true if `color` is a 6-digit hex string (RRGGBB, no leading `#`).
 *
 * @param {unknown} color
 * @returns {boolean}
 */
export function isValidColor(color) {
  return typeof color === 'string' && /^[0-9a-fA-F]{6}$/.test(color);
}

/**
 * Returns true if `threshold` is a whole-number string in [0, 441].
 * 441 is the maximum possible RGB distance (sqrt(255²+255²+255²) ≈ 441.67).
 *
 * @param {unknown} threshold
 * @returns {boolean}
 */
export function isValidThreshold(threshold) {
  if (typeof threshold !== 'string' || !/^\d+$/.test(threshold)) return false;
  const n = Number(threshold);
  return n >= 0 && n <= 441;
}

/**
 * Returns true if `box` is a valid bounding box string in `x,y,w,h` format where w and h are
 * positive integers. Used to validate the `box` query parameter of `POST /process?mode=click`.
 *
 * @param {unknown} box
 * @returns {boolean}
 */
export function isValidBox(box) {
  if (typeof box !== 'string') return false;
  const parts = box.split(',');
  if (parts.length !== 4) return false;
  const nums = parts.map((p) => Number(p.trim()));
  if (nums.some((n) => !Number.isInteger(n) || isNaN(n))) return false;
  return nums[2] > 0 && nums[3] > 0;
}

/**
 * Returns true if `classes` is a valid comma-separated list of COCO class name strings.
 * Each name must be non-empty and contain only letters, digits, spaces and hyphens.
 * Does not check whether the names are in the COCO catalog; the processor does that.
 *
 * @param {unknown} classes
 * @returns {boolean}
 */
export function isValidClasses(classes) {
  if (typeof classes !== 'string' || classes.trim().length === 0) return false;
  return classes.split(',').every((c) => /^[a-zA-Z0-9 -]+$/.test(c.trim()) && c.trim().length > 0);
}

/**
 * Returns true if `confidence` is a string representing a number greater than 0 and at most 1.
 * Zero is refused because the processor refuses it; catching it here gives an immediate 400
 * instead of a job that starts and then fails.
 *
 * @param {unknown} confidence
 * @returns {boolean}
 */
export function isValidConfidence(confidence) {
  if (typeof confidence !== 'string') return false;
  const n = Number(confidence);
  return !isNaN(n) && n > 0 && n <= 1;
}

/**
 * Returns true if `id` matches the standard UUID v4 format.
 * Used by jobStore to reject obviously invalid jobIds before hitting the
 * filesystem.
 *
 * @param {unknown} id
 * @returns {boolean}
 */
export function isUuid(id) {
  return (
    typeof id === 'string' &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)
  );
}
