const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const config = require('./config');
const jobs = require('./jobs');

// At most config.MAX_CONCURRENT_JOBS Java processes run at once. A job that
// arrives when they are all busy is marked 'queued' and starts, in order, as
// soon as a running one finishes.
let running = 0;
const waiting = [];

// Starts the job now if there is a free slot, otherwise queues it.
// Returns immediately either way.
function runJob(job) {
  if (running >= config.MAX_CONCURRENT_JOBS) {
    jobs.updateJob(job.id, { status: 'queued' });
    waiting.push(job);
    return;
  }
  start(job);
}

// Frees a slot and starts the next waiting job, if any.
function slotFreed() {
  running -= 1;
  const next = waiting.shift();
  if (next) start(next);
}

// Forgets running and waiting jobs. For tests only.
function resetQueue() {
  running = 0;
  waiting.length = 0;
}

// Starts the Java processor for a job.
// When Java exits, the job is marked 'done' or 'error'.
// `region` ("x,y,width,height") is optional; without it Java looks at the whole frame.
function start({ id, filename, targetColor, threshold, region }) {
  jobs.updateJob(id, { status: 'processing' });
  running += 1;
  // 'error' and 'close' can both fire for one process; free the slot only once.
  let slotReleased = false;
  const releaseSlot = () => {
    if (slotReleased) return;
    slotReleased = true;
    slotFreed();
  };

  const videoPath = path.join(config.VIDEO_DIR, filename);
  const csvName = `${filename}.csv`;
  const csvPath = path.join(config.RESULTS_DIR, csvName);

  const markError = (message) => {
    console.error(`Job ${id} failed: ${message}`);
    jobs.updateJob(id, { status: 'error', error: `Error processing video: ${message}` });
  };

  if (!fs.existsSync(config.JAR_PATH)) {
    markError(`processor jar not found at ${config.JAR_PATH}`);
    return releaseSlot();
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
  java.on('error', (err) => {
    markError(err.message);
    releaseSlot();
  });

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
    releaseSlot();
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

module.exports = { runJob, resetQueue };
