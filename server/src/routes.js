/**
 * The API endpoints:
 *   GET  /api/videos
 *   GET  /thumbnail/:filename
 *   POST /process/:filename
 *   GET  /process/:jobId/status
 */
const express = require("express");
const fs = require("fs/promises");
const path = require("path");
const { randomUUID } = require("crypto");

const {
  createCacheKey,
  findCachedResult,
} = require("./resultCache");

const { readDetectionStats } = require("./csvStats");

const VIDEO_EXTENSIONS = [
  ".mp4",
  ".mov",
  ".avi",
  ".mkv",
];

const HEX_COLOR = /^#?[0-9a-fA-F]{6}$/;
const WHOLE_NUMBER = /^\d+$/;
const MAX_THRESHOLD = 442;
const UUID = /^[0-9a-fA-F-]{36}$/;


/*
 * Sampling interval: seconds between the frames the JAR checks.
 * Optional; one frame per second when it isn't given.
 * Same limits as ArgumentParser.java, so the server rejects bad values
 * before starting Java.
 */
const DEFAULT_INTERVAL = 1;
const MIN_INTERVAL = 0.1;
const MAX_INTERVAL = 60;
const DECIMAL_NUMBER = /^\d+(\.\d+)?$/;

function isValidVideoFilename(filename) {
  return (
    typeof filename === "string" &&
    !filename.includes("/") &&
    !filename.includes("\\") &&
    !filename.includes("\0") &&
    VIDEO_EXTENSIONS.includes(
      path.extname(filename).toLowerCase()
    )
  );
}

function createRoutes({
  videosDir,
  resultsDir,
  jobStore,
  runProcessor,
  makeThumbnail,
}) {
  const router = express.Router();

  // Return available videos.
  router.get("/api/videos", async (req, res) => {
    try {
      const files = await fs.readdir(videosDir, {
        withFileTypes: true,
      });

      const videos = files
        .filter(
          (file) =>
            file.isFile() &&
            isValidVideoFilename(file.name)
        )
        .map((file) => file.name);

      res.json(videos);
    } catch (err) {
      res.status(500).json({
        error: "Error reading video directory",
      });
    }
  });

  // Return the first frame of a video.
  router.get("/thumbnail/:filename", async (req, res) => {
    const filename = req.params.filename;

    if (!isValidVideoFilename(filename)) {
      return res.status(400).json({
        error: "Invalid video filename.",
      });
    }

    const videoPath = path.join(videosDir, filename);

    try {
      const file = await fs.lstat(videoPath);

      if (!file.isFile()) {
        return res.status(400).json({
          error: "The requested video must be a regular file.",
        });
      }

      const jpeg = await makeThumbnail(videoPath);

      res.type("image/jpeg").send(jpeg);
    } catch (err) {
      res.status(500).json({
        error: "Error generating thumbnail",
      });
    }
  });

  // Process a video or reuse an existing CSV.
  router.post("/process/:filename", async (req, res) => {
    const filename = req.params.filename;
    const { targetColor, threshold, interval } = req.query;
    if (!isValidVideoFilename(filename)) {
      return res.status(400).json({
        error: "Invalid video filename.",
      });
    }

    if (!targetColor || !threshold) {
      return res.status(400).json({
        error:
          "Missing targetColor or threshold query parameter.",
      });
    }

    if (
      typeof targetColor !== "string" ||
      !HEX_COLOR.test(targetColor)
    ) {
      return res.status(400).json({
        error:
          "targetColor must be a 6-digit hex color, like ff0000.",
      });
    }

    if (
      typeof threshold !== "string" ||
      !WHOLE_NUMBER.test(threshold) ||
      Number(threshold) > MAX_THRESHOLD
    ) {
      return res.status(400).json({
        error:
          "threshold must be a whole number between 0 and 442.",
      });
    }

    if (
      interval !== undefined &&
      (typeof interval !== "string" ||
        !DECIMAL_NUMBER.test(interval) ||
        Number(interval) < MIN_INTERVAL ||
        Number(interval) > MAX_INTERVAL)
    ) {
      return res.status(400).json({
        error:
          "interval must be a number of seconds between 0.1 and 60.",
      });
    }

    const color = targetColor.replace(/^#/, "");
    const sampleSeconds =
      interval === undefined ? DEFAULT_INTERVAL : Number(interval);
    const videoPath = path.join(
      videosDir,
      filename
    );

    try {
      const file = await fs.lstat(videoPath);

      if (!file.isFile()) {
        return res.status(400).json({
          error:
            "The requested video must be a regular file.",
        });
      }
    } catch {
      return res.status(400).json({
        error: `Video not found: ${filename}`,
      });
    }



    try {
      // Identify the video and processing settings.
      const cacheKey = await createCacheKey({
        videoPath,
        targetColor: color,
        threshold,
        interval: sampleSeconds,
      });

      // Check whether a completed result already exists.
      const cached = await findCachedResult(
        jobStore,
        resultsDir,
        cacheKey
      );

      if (cached) {
        console.log(
          `Reusing cached result for ${filename}`
        );

        return res.status(200).json({
          jobId: cached.jobId,
          cached: true,
        });
      }

      // No cached result: start a new processing job.
      const jobId = randomUUID();
      const resultName = `${jobId}.csv`;

      await jobStore.save(jobId, {
        status: "processing",
        video: filename,
        targetColor: color,
        threshold: Number(threshold),
        interval: sampleSeconds,
        cacheKey,
        result: `/results/${resultName}`,
      });

      runProcessor(
        {
          videoPath,
          resultPath: path.join(
            resultsDir,
            resultName
          ),
          targetColor: color,
          threshold,
          interval: sampleSeconds,
          logPath: jobStore.logFileFor(jobId),
        },
        (error) => {
          const changes = error
            ? {
                status: "error",
                error:
                  `Error processing video: ${error.message}`,
              }
            : {
                status: "done",
              };

          jobStore
            .update(jobId, changes)
            .catch((err) =>
              console.error(
                `Could not update job ${jobId}:`,
                err
              )
            );
        }
      );

      res.status(202).json({
        jobId,
      });
    } catch (err) {
      console.error("Error starting job:", err);

      res.status(500).json({
        error: "Error starting job",
      });
    }
  });

  // Return the current processing status.
  router.get("/process/:jobId/status", async (req, res) => {
    const { jobId } = req.params;

    if (!UUID.test(jobId)) {
      return res.status(404).json({
        error: "Job ID not found",
      });
    }

    try {
      const job = await jobStore.find(jobId);

      if (!job) {
        return res.status(404).json({
          error: "Job ID not found",
        });
      }

      if (job.status === "done") {
        const answer = {
          status: "done",
          result: job.result,
        };

        // Add how often the color was found, read from the job's CSV
        const csvPath = path.join(resultsDir, `${jobId}.csv`);
        const stats = await readDetectionStats(csvPath, job.interval || 1);

        // If the CSV is missing, the answer is sent without stats
        if (stats) {
          answer.stats = stats;
        }

        return res.json(answer);
      }


      
      if (job.status === "error") {
        return res.json({
          status: "error",
          error: job.error,
        });
      }

      return res.json({
        status: "processing",
      });
    } catch (err) {
      res.status(500).json({
        error: "Error fetching job status",
      });
    }
  });

  return router;
}

module.exports = createRoutes;