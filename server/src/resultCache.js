const fs = require("fs/promises");
const { createReadStream } = require("fs");
const { createHash } = require("crypto");
const path = require("path");

const CACHE_VERSION = 1;

async function hashVideo(videoPath) {
  const hash = createHash("sha256");

  for await (const chunk of createReadStream(videoPath)) {
    hash.update(chunk);
  }

  return hash.digest("hex");
}
async function createCacheKey({
  videoPath,
  targetColor,
  threshold,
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
  };

  return createHash("sha256")
    .update(JSON.stringify(settings))
    .digest("hex");
}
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