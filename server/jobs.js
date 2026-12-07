const Database = require('better-sqlite3');
const config = require('./config');

// Opening the file creates it if it doesn't exist yet.
const db = new Database(config.DB_PATH);

db.exec(`
  CREATE TABLE IF NOT EXISTS jobs (
    id           TEXT PRIMARY KEY,
    filename     TEXT NOT NULL,
    target_color TEXT NOT NULL,
    threshold    INTEGER NOT NULL,
    status       TEXT NOT NULL,
    result       TEXT,
    error        TEXT,
    created_at   TEXT DEFAULT CURRENT_TIMESTAMP
  )
`);

// Databases created before these features don't have their columns yet.
const columns = db.prepare('PRAGMA table_info(jobs)').all().map((col) => col.name);
if (!columns.includes('progress')) {
  db.exec('ALTER TABLE jobs ADD COLUMN progress INTEGER');
}
// The area the processor looked in, as "x,y,width,height". NULL means the whole frame.
if (!columns.includes('region')) {
  db.exec('ALTER TABLE jobs ADD COLUMN region TEXT');
}

// A job can only be running or waiting while this server process is alive.
// Anything still marked that way is left over from a crash or restart, so it
// would otherwise look busy forever (and block new jobs for the same video).
function failActiveJobs(reason) {
  db.prepare(
    "UPDATE jobs SET status = 'error', error = ? WHERE status IN ('processing', 'queued')"
  ).run(reason);
}
failActiveJobs('Error processing video: the server restarted before this job finished');

// Prepared statements are compiled once and reused. The ? placeholders
// (and @names) are filled in safely by SQLite, which prevents SQL injection.
const insertStmt = db.prepare(`
  INSERT INTO jobs (id, filename, target_color, threshold, region, status)
  VALUES (@id, @filename, @targetColor, @threshold, @region, 'processing')
`);
const updateStmt = db.prepare(`
  UPDATE jobs SET status = @status, result = @result, error = @error WHERE id = @id
`);
const progressStmt = db.prepare('UPDATE jobs SET progress = @progress WHERE id = @id');
const activeStmt = db.prepare(
  "SELECT 1 FROM jobs WHERE filename = ? AND status IN ('processing', 'queued') LIMIT 1"
);
const getStmt = db.prepare('SELECT * FROM jobs WHERE id = ?');

// `region` is optional: "x,y,width,height", or null for the whole frame.
function createJob({ id, filename, targetColor, threshold, region = null }) {
  insertStmt.run({ id, filename, targetColor, threshold, region });
}

function updateJob(id, { status, result = null, error = null }) {
  updateStmt.run({ id, status, result, error });
}

// Saves how far along a running job is, as a whole percent from 0 to 100.
function updateProgress(id, progress) {
  progressStmt.run({ id, progress });
}

// True if the video already has a job that is running or waiting. Two jobs
// for one video would write the same result file.
function hasActiveJob(filename) {
  return Boolean(activeStmt.get(filename));
}

// Returns the job, or null if there's no job with that ID.
function getJob(id) {
  const row = getStmt.get(id);
  if (!row) return null;
  return {
    id: row.id,
    filename: row.filename,
    targetColor: row.target_color,
    threshold: row.threshold,
    region: row.region,
    status: row.status,
    result: row.result,
    error: row.error,
    progress: row.progress,
    createdAt: row.created_at,
  };
}

module.exports = { createJob, updateJob, updateProgress, getJob, hasActiveJob, failActiveJobs };
