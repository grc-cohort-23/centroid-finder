import { spawn as nodeSpawn } from 'child_process';
import { access } from 'fs/promises';
import { config } from '../config.js';

/**
 * Spawns the Java processor JAR as a background process and updates the job
 * record when it finishes or fails.
 *
 * When `mode` is omitted the original VideoSummaryApp is called with four
 * positional arguments (backward-compatible). When `mode` is provided, the new
 * TrackingApp is called with named flags and writes both a tracks CSV and a
 * summary JSON; the job result becomes `{ tracks, summary, annotated }` instead
 * of a plain CSV path. `annotated` is the served path of the annotated MP4, or
 * null when the processor did not write one (it writes every sampled frame, with
 * or without detections, so it only skips the file when no frame was sampled).
 *
 * @param {object}   opts
 * @param {string}   opts.jobId          - UUID for the job
 * @param {string}   opts.jarPath        - absolute path to videoprocessor.jar
 * @param {string}   opts.videoPath      - absolute path to the input video file
 * @param {string}   opts.outputPath     - absolute path where the JAR writes the CSV
 * @param {string}   [opts.summaryPath]  - absolute path for the summary JSON (mode only)
 * @param {string}   [opts.annotatedPath] - absolute path for the annotated MP4 (mode only)
 * @param {string}   [opts.targetColor]  - 6-char hex color (RRGGBB), color mode
 * @param {string}   [opts.threshold]    - integer threshold as string, color mode
 * @param {string}   [opts.mode]         - TrackingApp mode id; omit to use VideoSummaryApp
 * @param {string}   [opts.box]          - "x,y,w,h" bounding box string, click mode
 * @param {string}   [opts.classes]      - comma-separated COCO class names, objects mode
 * @param {string}   [opts.confidence]   - float 0–1 as string, objects/animals/cars mode
 * @param {string}   [opts.line]         - "x1,y1,x2,y2" counting line, cars mode
 * @param {Function} [opts.spawnFn]      - injectable spawn function; defaults to child_process.spawn
 * @param {number}   [opts.timeoutMs]    - kill the processor after this long, so a hung job frees its slot
 * @param {Function}  opts.updateJob     - `store.updateJob` from the injected job store
 */
export function runJob({
  jobId,
  jarPath,
  videoPath,
  outputPath,
  summaryPath,
  annotatedPath,
  targetColor,
  threshold,
  mode,
  box,
  classes,
  confidence,
  line,
  spawnFn = nodeSpawn,
  timeoutMs = config.jobTimeoutMinutes * 60_000,
  updateJob,
}) {
  let args;
  if (mode) {
    // TrackingApp with named flags
    args = [
      '-cp', jarPath, 'TrackingApp',
      '--input', videoPath,
      '--output', outputPath,
      '--summary', summaryPath,
      '--mode', mode,
    ];
    if (mode === 'color') {
      args.push('--color', targetColor, '--threshold', threshold);
    } else if (mode === 'click') {
      args.push('--box', box);
    } else if (mode === 'objects') {
      if (classes) args.push('--classes', classes);
      if (confidence) args.push('--confidence', confidence);
    } else if (mode === 'animals') {
      if (confidence) args.push('--confidence', confidence);
    } else if (mode === 'cars') {
      if (confidence) args.push('--confidence', confidence);
      if (line) args.push('--line', line);
    }
    if (annotatedPath) {
      args.push('--annotated', annotatedPath);
    }
  } else {
    // VideoSummaryApp: positional args (backward compat)
    args = ['-jar', jarPath, videoPath, outputPath, targetColor, threshold];
  }

  let stderrOutput = '';
  const child = spawnFn(
    'java',
    args,
    { detached: true, stdio: ['ignore', 'ignore', 'pipe'] }
  );

  child.stderr.on('data', (chunk) => { stderrOutput += chunk.toString(); });

  // SIGKILL because a processor stuck in native code may never act on a polite SIGTERM.
  // The kill makes 'exit' fire, which records the error below.
  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    console.error(`[job ${jobId}] timed out after ${timeoutMs / 60_000} minutes, stopping it`);
    child.kill('SIGKILL');
  }, timeoutMs);
  timer.unref();

  child.on('error', async (err) => {
    clearTimeout(timer);
    console.error(`[job ${jobId}] spawn error:`, err.message);
    await updateJob(jobId, { status: 'error', error: 'Error processing video: could not start the processor' })
      .catch(console.error);
  });

  child.on('exit', async (code) => {
    clearTimeout(timer);
    try {
      let outputExists = true;
      await access(outputPath).catch(() => { outputExists = false; });

      if (code === 0 && outputExists) {
        let result;
        if (mode) {
          let annotated = null;
          if (annotatedPath) {
            const annotatedExists = await access(annotatedPath).then(() => true).catch(() => false);
            if (annotatedExists) annotated = `/results/${jobId}.annotated.mp4`;
          }
          result = { tracks: `/results/${jobId}.tracks.csv`, summary: `/results/${jobId}.summary.json`, annotated };
        } else {
          result = `/results/${jobId}.csv`;
        }
        await updateJob(jobId, { status: 'done', result });
      } else {
        if (stderrOutput.trim()) {
          console.error(`[job ${jobId}] stderr:`, stderrOutput.trim());
        }
        await updateJob(jobId, {
          status: 'error',
          error: timedOut
            ? `Error processing video: stopped after ${timeoutMs / 60_000} minutes`
            : `Error processing video: exited with code ${code}`,
        });
      }
    } catch (err) {
      console.error('Could not update job', jobId, err);
    }
  });

  child.unref();
}
