const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const config = require('./config');
const jobs = require('./jobs');

// Starts the Java processor for a job and returns immediately.
// When Java exits, the job is marked 'done' or 'error'.
// `region` ("x,y,width,height") is optional; without it Java looks at the whole frame.
function runJob({ id, filename, targetColor, threshold, region }) {
  const videoPath = path.join(config.VIDEO_DIR, filename);
  const csvName = `${filename}.csv`;
  const csvPath = path.join(config.RESULTS_DIR, csvName);

  const markError = (message) => {
    console.error(`Job ${id} failed: ${message}`);
    jobs.updateJob(id, { status: 'error', error: `Error processing video: ${message}` });
  };

  if (!fs.existsSync(config.JAR_PATH)) {
    return markError(`processor jar not found at ${config.JAR_PATH}`);
  }

  // Remove an old result for this video so a stale CSV can't be mistaken for a new one.
  fs.mkdirSync(config.RESULTS_DIR, { recursive: true });
  fs.rmSync(csvPath, { force: true });

  const args = [
    '-jar', config.JAR_PATH,
    videoPath, csvPath, targetColor, String(threshold),
  ];
  if (region) args.push(region);

  const java = spawn('java', args);

  // Java prints "PROGRESS <percent>" lines. A chunk can end mid-line, so keep
  // the unfinished part until the rest arrives.
  let pending = '';
  java.stdout.on('data', (chunk) => {
    pending += chunk;
    const lines = pending.split('\n');
    pending = lines.pop();
    for (const line of lines) {
      const match = /^PROGRESS (\d{1,3})\s*$/.exec(line);
      if (match) jobs.updateProgress(id, Math.min(Number(match[1]), 100));
    }
  });

  let errorOutput = '';
  java.stderr.on('data', (chunk) => { errorOutput += chunk; });

  // 'error' fires if Java couldn't be started (e.g. java isn't installed).
  java.on('error', (err) => markError(err.message));

  java.on('close', (code) => {
    // The processor exits non-zero on failure. The CSV check guards against
    // a run that exited cleanly but never wrote its output.
    if (code === 0 && fs.existsSync(csvPath)) {
      console.log(`Job ${id} done: ${csvName}`);
      jobs.updateJob(id, { status: 'done', result: `/results/${csvName}` });
      jobs.updateProgress(id, 100);
    } else {
      markError(lastErrorLine(errorOutput) || `processor exited with code ${code}`);
    }
  });
}

// Java/ffmpeg print lots of noise to stderr; the most useful message is
// usually the last line that isn't a stack-trace line.
function lastErrorLine(text) {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line && !line.startsWith('at ') && !line.startsWith('[swscaler'))
    .pop();
}

module.exports = { runJob };
