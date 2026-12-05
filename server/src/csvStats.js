/**
 * Detection statistics for a finished job's CSV.
 *
 * Each CSV line looks like "seconds,x,y", one line per sampled frame.
 * A line with x = -1 and y = -1 means the color wasn't found in that frame.
 */
const fs = require("fs/promises");

// The x and y the Java processor writes when the color isn't found
const NOT_FOUND = -1;

// Rounds a number to the given decimal places, e.g. roundTo(66.6666, 1) = 66.7
function roundTo(value, decimals) {
  const factor = Math.pow(10, decimals);
  return Math.round(value * factor) / factor;
}

/**
 * Counts how often the target color was found in a job's CSV.
 *
 * @param {string} csvText the whole CSV file as text
 * @param {number} savedInterval the job's sampling interval, used only when
 *        the CSV has fewer than 2 lines (so the gap can't be measured)
 */
function calculateDetectionStats(csvText, savedInterval = 1) {
  const lines = csvText.split("\n");

  let totalFrames = 0;
  let detectedFrames = 0;
  const times = [];

  for (const line of lines) {
    const parts = line.trim().split(",");

    // Skip blank or broken lines: a real line has exactly 3 parts
    if (parts.length !== 3) {
      continue;
    }

    const seconds = Number(parts[0]);
    const x = Number(parts[1]);
    const y = Number(parts[2]);

    // Skip a line whose time isn't a number
    if (Number.isNaN(seconds)) {
      continue;
    }

    totalFrames++;
    times.push(seconds);

    // Found, unless both x and y are -1
    if (x !== NOT_FOUND || y !== NOT_FOUND) {
      detectedFrames++;
    }
  }

  /*
   * Seconds between frames: measured from the first two lines of the CSV,
   * so it's right even if the saved setting and Java ever disagree.
   */
  let secondsBetweenFrames = savedInterval;
  if (times.length >= 2 && times[1] > times[0]) {
    secondsBetweenFrames = roundTo(times[1] - times[0], 3);
  }

  // No frames means 0%, instead of dividing by zero
  let percentDetected = 0;
  if (totalFrames > 0) {
    percentDetected = roundTo((detectedFrames / totalFrames) * 100, 1);
  }

  return {
    totalFrames,
    detectedFrames,
    secondsBetweenFrames,
    secondsDetected: roundTo(detectedFrames * secondsBetweenFrames, 3),
    percentDetected,
  };
}

/**
 * Reads a job's CSV file and returns its detection stats.
 * Returns null if the file doesn't exist (for example, it was deleted),
 * so the status endpoint can still answer.
 */
async function readDetectionStats(csvPath, savedInterval = 1) {
  let csvText;

  try {
    csvText = await fs.readFile(csvPath, "utf8");
  } catch (err) {
    if (err.code === "ENOENT") {
      return null;
    }
    throw err;
  }

  return calculateDetectionStats(csvText, savedInterval);
}

module.exports = { calculateDetectionStats, readDetectionStats };