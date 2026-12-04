import { spawn as nodeSpawn } from 'child_process';
import { access } from 'fs/promises';

/**
 * Spawns the Java processor JAR as a background process and updates the job
 * record when it finishes or fails.
 *
 * When `mode` is omitted the original VideoSummaryApp is called with four
 * positional arguments (backward-compatible). When `mode` is provided, the new
 * TrackingApp is called with named flags and writes both a tracks CSV and a
 * summary JSON; the job result becomes `{ tracks, summary }` instead of a plain
 * CSV path.
 *
 * @param {object}   opts
 * @param {string}   opts.jobId       - UUID for the job
 * @param {string}   opts.jarPath     - absolute path to videoprocessor.jar
 * @param {string}   opts.videoPath   - absolute path to the input video file
 * @param {string}   opts.outputPath  - absolute path where the JAR writes the CSV
 * @param {string}   [opts.summaryPath] - absolute path for the summary JSON (mode only)
 * @param {string}   [opts.targetColor] - 6-char hex color (RRGGBB), color mode
 * @param {string}   [opts.threshold]   - integer threshold as string, color mode
 * @param {string}   [opts.mode]        - TrackingApp mode id; omit to use VideoSummaryApp
 * @param {string}   [opts.box]         - "x,y,w,h" bounding box string, click mode
 * @param {Function} [opts.spawnFn]   - injectable spawn function; defaults to child_process.spawn
 * @param {Function}  opts.updateJob   - `store.updateJob` from the injected job store
 */
export function runJob({
  jobId,
  jarPath,
  videoPath,
  outputPath,
  summaryPath,
  targetColor,
  threshold,
  mode,
  box,
  spawnFn = nodeSpawn,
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

  child.on('error', async (err) => {
    console.error(`[job ${jobId}] spawn error:`, err.message);
    await updateJob(jobId, { status: 'error', error: 'Error processing video: could not start the processor' })
      .catch(console.error);
  });

  child.on('exit', async (code) => {
    try {
      let outputExists = true;
      await access(outputPath).catch(() => { outputExists = false; });

      if (code === 0 && outputExists) {
        const result = mode
          ? { tracks: `/results/${jobId}.tracks.csv`, summary: `/results/${jobId}.summary.json` }
          : `/results/${jobId}.csv`;
        await updateJob(jobId, { status: 'done', result });
      } else {
        if (stderrOutput.trim()) {
          console.error(`[job ${jobId}] stderr:`, stderrOutput.trim());
        }
        await updateJob(jobId, {
          status: 'error',
          error: `Error processing video: exited with code ${code}`,
        });
      }
    } catch (err) {
      console.error('Could not update job', jobId, err);
    }
  });

  child.unref();
}
