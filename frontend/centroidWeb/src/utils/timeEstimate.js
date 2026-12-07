export const SECONDS_PER_PIXEL = 7.3e-8
export const BASE_STARTUP_SECONDS = 0.5
export const DEFAULT_FPS = 30

/**
 * Estimates full-video processing time in seconds on the client side using
 * video resolution (width * height) multiplied by video length (duration or frame count).
 *
 * @param {Object|null|undefined} preview
 * @param {number} [preview.width] - Frame width in pixels.
 * @param {number} [preview.height] - Frame height in pixels.
 * @param {number} [preview.durationSeconds] - Video duration in seconds.
 * @param {number} [preview.totalFrames] - Total number of video frames.
 * @returns {number|null} Whole estimated seconds (minimum 1), or null if metadata is unavailable.
 */
export function estimateProcessingSeconds(preview) {
  if (!preview) return null
  const { width, height, durationSeconds, totalFrames } = preview
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
    return null
  }

  const hasFrames = Number.isFinite(totalFrames) && totalFrames > 0
  const hasDuration = Number.isFinite(durationSeconds) && durationSeconds > 0
  if (!hasFrames && !hasDuration) {
    return null
  }

  const effectiveFrames = hasFrames ? totalFrames : durationSeconds * DEFAULT_FPS
  const resolution = width * height
  const rawSeconds = BASE_STARTUP_SECONDS + resolution * effectiveFrames * SECONDS_PER_PIXEL
  return Math.max(1, Math.round(rawSeconds))
}

/**
 * Formats a duration in seconds into a concise, human-readable string.
 *
 * @param {number} totalSeconds - Non-negative duration in seconds.
 * @returns {string} Formatted duration such as "12 sec" or "1 min 37 sec".
 */
export function formatDuration(totalSeconds) {
  if (!Number.isFinite(totalSeconds) || totalSeconds < 0) return '0 sec'
  const rounded = Math.round(totalSeconds)
  if (rounded === 0) return '< 1 sec'
  if (rounded < 60) return `${rounded} sec`

  const hours = Math.floor(rounded / 3600)
  const minutes = Math.floor((rounded % 3600) / 60)
  const seconds = rounded % 60

  if (hours > 0) {
    return minutes > 0 ? `${hours} hr ${minutes} min` : `${hours} hr`
  }
  return seconds > 0 ? `${minutes} min ${seconds} sec` : `${minutes} min`
}
