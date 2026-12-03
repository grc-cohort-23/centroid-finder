/**
 * hashVideo() identifies the actual contents of video
 * createCacheKey() combines the video hash with the processing settings to create a unique key
 * findCachedResult() searches completed jobs for a matching result
 */

const fs = require("fs/promises");
const { createReadStream } = require("fs");
const { createHash } = require("crypto");
const path = require("path");

/*
 * Bump this when the key's contents change, so results made under the
 * old key format are never reused by mistake.
 * Version 2 added the sampling interval.
 */
const CACHE_VERSION = 2;

// Generate a SHA-256 hash of the video's contents.
async function hashVideo(videoPath) {
  const hash = createHash("sha256");

  for await (const chunk of createReadStream(videoPath)) {
    hash.update(chunk);
  }

  return hash.digest("hex");
}

// Generate a unique key for the video and processing settings.
async function createCacheKey({
  videoPath,
  targetColor,
  threshold,
  interval = 1,

}) {
  const videoHash = await hashVideo(videoPath);

  const settings = {
    version: CACHE_VERSION,
    video: path.basename(videoPath),
    videoHash,
    targetColor: targetColor
      .replace(/^#/, "")
      .toLowerCase(),
    threshold: Number(threshold),
    interval: Number(interval),

  };

  return createHash("sha256")
    .update(JSON.stringify(settings))
    .digest("hex");
}

// Search completed jobs for a matching result.
async function findCachedResult(
  jobStore,
  resultsDir,
  cacheKey
) {
  const files = await fs.readdir(jobStore.jobsDir);

  for (const file of files) {
    if (!file.endsWith(".json")) continue;

    const jobId = path.basename(file, ".json");

    if (!/^[0-9a-f-]{36}$/i.test(jobId)) {
      continue;
    }

    try {
      const job = await jobStore.find(jobId);

      if (
        !job ||
        job.status !== "done" ||
        job.cacheKey !== cacheKey
      ) {
        continue;
      }

      const resultName = `${jobId}.csv`;

      if (job.result !== `/results/${resultName}`) {
        continue;
      }

      const resultPath = path.join(
        resultsDir,
        resultName
      );

      const resultFile = await fs.lstat(resultPath);

      if (!resultFile.isFile()) {
        continue;
      }

      return {
        jobId,
        result: job.result,
      };
    } catch {
      // Skip missing CSVs or unreadable job files.
      continue;
    }
  }

  return null;
}

module.exports = {
  createCacheKey,
  findCachedResult,
};