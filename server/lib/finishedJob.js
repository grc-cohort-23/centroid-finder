/**
 * Validation for a finished job that the browser computed itself (the WebGPU path, M2-F3).
 *
 * The browser sends the same two files `TrackingApp` writes: a tracks CSV and a summary JSON, in
 * the format of `docs/planning/tracksFormat.md`. Nothing here trusts the client: both files are
 * parsed strictly, and the CSV and the summary must agree with each other, so a reader of
 * `results/<jobId>.tracks.csv` never meets a file the processor could not have written.
 *
 * Every function returns `{ ok: true, ... }` or `{ ok: false, error }` with a message that is safe
 * to send back in a 400 response. None of them touch the disk.
 */

/** The header row of a tracks CSV, exactly as `docs/planning/tracksFormat.md` defines it. */
export const TRACKS_HEADER = 'timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h';

const TIMESTAMP = /^\d+\.\d{2}$/;
const CONFIDENCE = /^(0\.\d{2}|1\.00)$/;
const WHOLE_NUMBER = /^\d+$/;
const POSITIVE_WHOLE_NUMBER = /^[1-9]\d*$/;

/**
 * Parses and checks a tracks CSV.
 *
 * Rules (all from the format doc): the exact header; `\n` line endings; 11 columns per row;
 * `timestamp` with two decimals; `frame` a whole number; `track_id` a whole number from 1;
 * `label` lowercase without commas or quotes; `confidence` 0.00 to 1.00 with two decimals;
 * `x`, `y`, `box_x`, `box_y` whole numbers; `box_w` and `box_h` whole numbers from 1; rows ordered
 * by `frame` and then by `track_id`. A header with no rows is fine: nothing was found.
 *
 * @param {string} text - the file content
 * @returns {{ ok: true, rows: Array<{ frame: number, trackId: number, label: string }> } | { ok: false, error: string }}
 */
export function parseTracksCsv(text) {
  if (typeof text !== 'string') return { ok: false, error: 'tracks must be a CSV file.' };
  if (text.includes('\r')) return { ok: false, error: 'tracks CSV must use \\n line endings.' };

  const lines = text.split('\n');
  if (lines[lines.length - 1] === '') lines.pop(); // one trailing newline is fine
  if (lines[0] !== TRACKS_HEADER) {
    return { ok: false, error: `tracks CSV header must be exactly: ${TRACKS_HEADER}` };
  }

  const rows = [];
  let previous = null;
  for (let i = 1; i < lines.length; i++) {
    const fail = (why) => ({ ok: false, error: `tracks CSV line ${i + 1}: ${why}` });
    const cols = lines[i].split(',');
    if (cols.length !== 11) return fail(`expected 11 columns, found ${cols.length}.`);
    const [timestamp, frame, trackId, label, confidence, x, y, boxX, boxY, boxW, boxH] = cols;

    if (!TIMESTAMP.test(timestamp)) return fail('timestamp must be seconds with 2 decimals.');
    if (!WHOLE_NUMBER.test(frame)) return fail('frame must be a whole number.');
    if (!POSITIVE_WHOLE_NUMBER.test(trackId)) return fail('track_id must be a whole number from 1.');
    if (label.length === 0 || label.includes('"') || label !== label.toLowerCase()) {
      return fail('label must be lowercase text without quotes or commas.');
    }
    if (!CONFIDENCE.test(confidence)) return fail('confidence must be 0.00 to 1.00 with 2 decimals.');
    for (const [name, value] of [['x', x], ['y', y], ['box_x', boxX], ['box_y', boxY]]) {
      if (!WHOLE_NUMBER.test(value)) return fail(`${name} must be a whole number.`);
    }
    for (const [name, value] of [['box_w', boxW], ['box_h', boxH]]) {
      if (!POSITIVE_WHOLE_NUMBER.test(value)) return fail(`${name} must be a whole number from 1.`);
    }

    const row = { frame: Number(frame), trackId: Number(trackId), label };
    if (previous && (row.frame < previous.frame || (row.frame === previous.frame && row.trackId <= previous.trackId))) {
      return fail('rows must be ordered by frame, then by track_id, with no repeats.');
    }
    previous = row;
    rows.push(row);
  }
  return { ok: true, rows };
}

/**
 * @param {unknown} v
 * @returns {boolean} true for a whole number from `min` up
 */
function isWholeNumberFrom(v, min) {
  return Number.isInteger(v) && v >= min;
}

/**
 * @param {unknown} v
 * @returns {boolean} true for a finite number of at least `min`
 */
function isNumberFrom(v, min) {
  return typeof v === 'number' && Number.isFinite(v) && v >= min;
}

/**
 * Parses and checks a summary JSON (format version 1).
 *
 * Checks the fields every reader relies on: `version` 1, `mode` equal to the mode the client said
 * it ran, `video` size and duration, `sampling`, the `tracks` list, `counts` and `backend`.
 * `annotated_video` must be null or absent, because the browser path writes no annotated video and
 * the server would have nothing to serve for it. Extra fields (for example `params`) are allowed,
 * as the format doc says later versions may add them.
 *
 * @param {string} text - the file content
 * @param {string} mode - the mode id from the request
 * @returns {{ ok: true, summary: object } | { ok: false, error: string }}
 */
export function parseSummaryJson(text, mode) {
  let summary;
  try {
    summary = JSON.parse(text);
  } catch {
    return { ok: false, error: 'summary must be valid JSON.' };
  }
  const fail = (why) => ({ ok: false, error: `summary: ${why}` });

  if (summary === null || typeof summary !== 'object' || Array.isArray(summary)) return fail('must be a JSON object.');
  if (summary.version !== 1) return fail('version must be 1.');
  if (summary.mode !== mode) return fail(`mode must be "${mode}", the mode of the request.`);

  const video = summary.video;
  if (!video || !isWholeNumberFrom(video.width, 1) || !isWholeNumberFrom(video.height, 1) || !isNumberFrom(video.duration, 0)) {
    return fail('video needs a whole width and height of at least 1 and a duration of at least 0.');
  }
  const sampling = summary.sampling;
  if (!sampling || !isNumberFrom(sampling.fps, Number.MIN_VALUE) || !isWholeNumberFrom(sampling.frames_sampled, 0)) {
    return fail('sampling needs fps above 0 and a whole frames_sampled of at least 0.');
  }
  if (typeof summary.backend !== 'string' || summary.backend.length === 0 || summary.backend.length > 20) {
    return fail('backend must be a short text such as "webgpu".');
  }
  if (summary.annotated_video !== undefined && summary.annotated_video !== null) {
    return fail('annotated_video must be null: a browser job has no annotated video.');
  }

  if (!Array.isArray(summary.tracks)) return fail('tracks must be a list.');
  const seen = new Set();
  for (const t of summary.tracks) {
    const valid = t && isWholeNumberFrom(t.id, 1) && typeof t.label === 'string' && t.label.length > 0
      && isNumberFrom(t.first_seen, 0) && isNumberFrom(t.last_seen, t.first_seen)
      && isWholeNumberFrom(t.frames, 1) && isNumberFrom(t.avg_confidence, 0) && t.avg_confidence <= 1;
    if (!valid) return fail('each track needs id, label, first_seen, last_seen, frames and avg_confidence in range.');
    if (seen.has(t.id)) return fail(`track id ${t.id} appears twice.`);
    seen.add(t.id);
  }

  const counts = summary.counts;
  if (!counts || typeof counts !== 'object' || Array.isArray(counts)
    || !Object.values(counts).every((n) => isWholeNumberFrom(n, 0))) {
    return fail('counts must map each label to a whole number.');
  }
  return { ok: true, summary };
}

/**
 * Checks that the CSV and the summary describe the same tracks: the same ids, the same label for
 * each id, and for each id the summary's `frames` equal to the number of CSV rows.
 *
 * @param {Array<{ trackId: number, label: string }>} rows - from {@link parseTracksCsv}
 * @param {{ tracks: Array<{ id: number, label: string, frames: number }> }} summary - from {@link parseSummaryJson}
 * @returns {{ ok: true } | { ok: false, error: string }}
 */
export function checkConsistency(rows, summary) {
  const fromCsv = new Map();
  for (const { trackId, label } of rows) {
    const entry = fromCsv.get(trackId) || { label, frames: 0 };
    if (entry.label !== label) {
      return { ok: false, error: `tracks CSV: track ${trackId} has more than one label.` };
    }
    entry.frames++;
    fromCsv.set(trackId, entry);
  }
  if (fromCsv.size !== summary.tracks.length) {
    return { ok: false, error: `summary lists ${summary.tracks.length} tracks but the CSV has ${fromCsv.size}.` };
  }
  for (const t of summary.tracks) {
    const entry = fromCsv.get(t.id);
    if (!entry) return { ok: false, error: `summary track ${t.id} has no rows in the CSV.` };
    if (entry.label !== t.label) return { ok: false, error: `track ${t.id} is "${t.label}" in the summary but "${entry.label}" in the CSV.` };
    if (entry.frames !== t.frames) {
      return { ok: false, error: `track ${t.id} has frames ${t.frames} in the summary but ${entry.frames} rows in the CSV.` };
    }
  }
  return { ok: true };
}
