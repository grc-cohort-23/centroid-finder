// Unit tests for the strict checks on a tracks CSV and summary JSON uploaded by the browser.

import { test } from 'node:test';
import assert from 'node:assert/strict';
import { TRACKS_HEADER, parseTracksCsv, parseSummaryJson, checkConsistency } from '../lib/finishedJob.js';

const ROW_1 = '0.00,0,1,face,0.91,412,288,360,250,104,76';
const ROW_2 = '0.00,0,2,face,0.84,120,300,98,240,44,120';
const ROW_3 = '0.10,1,1,face,0.90,418,289,366,251,104,76';
const csv = (...rows) => [TRACKS_HEADER, ...rows].join('\n') + '\n';

/** A valid summary for two face tracks: track 1 has 2 rows, track 2 has 1. */
function makeSummary(overrides = {}) {
  return {
    version: 1,
    mode: 'faces',
    params: { confidence: 0.4, fps: 10 },
    video: { width: 1280, height: 720, duration: 20.0 },
    sampling: { fps: 10, frames_sampled: 200 },
    tracks: [
      { id: 1, label: 'face', first_seen: 0.0, last_seen: 0.1, frames: 2, avg_confidence: 0.905 },
      { id: 2, label: 'face', first_seen: 0.0, last_seen: 0.0, frames: 1, avg_confidence: 0.84 },
    ],
    counts: { face: 2 },
    backend: 'webgpu',
    annotated_video: null,
    ...overrides,
  };
}

test('parseTracksCsv accepts the example from the format doc', () => {
  const result = parseTracksCsv(csv(ROW_1, ROW_2, ROW_3));
  assert.equal(result.ok, true);
  assert.equal(result.rows.length, 3);
  assert.deepEqual(result.rows[2], { frame: 1, trackId: 1, label: 'face' });
});

test('parseTracksCsv accepts a header with no rows and a missing final newline', () => {
  assert.equal(parseTracksCsv(`${TRACKS_HEADER}\n`).ok, true);
  assert.equal(parseTracksCsv(TRACKS_HEADER).ok, true);
});

test('parseTracksCsv refuses a wrong header, \\r\\n endings and non-text', () => {
  assert.equal(parseTracksCsv('timestamp,x,y\n0.00,1,2\n').ok, false);
  assert.equal(parseTracksCsv(csv(ROW_1).replace(/\n/g, '\r\n')).ok, false);
  assert.equal(parseTracksCsv(undefined).ok, false);
});

test('parseTracksCsv names the line and the problem for a bad row', () => {
  const cases = [
    ['0.0,0,1,face,0.91,1,2,3,4,5,6', 'timestamp'],
    ['0.00,0,0,face,0.91,1,2,3,4,5,6', 'track_id'],
    ['0.00,0,1,Face,0.91,1,2,3,4,5,6', 'label'],
    ['0.00,0,1,face,1.50,1,2,3,4,5,6', 'confidence'],
    ['0.00,0,1,face,0.91,-1,2,3,4,5,6', 'x'],
    ['0.00,0,1,face,0.91,1,2,3,4,0,6', 'box_w'],
    ['0.00,0,1,face,0.91,1,2,3,4,5', 'columns'],
  ];
  for (const [row, word] of cases) {
    const result = parseTracksCsv(csv(row));
    assert.equal(result.ok, false, row);
    assert.match(result.error, /line 2/);
    assert.match(result.error, new RegExp(word));
  }
});

test('parseTracksCsv requires rows ordered by frame then track_id, with no repeats', () => {
  assert.equal(parseTracksCsv(csv(ROW_3, ROW_1)).ok, false);
  assert.equal(parseTracksCsv(csv(ROW_2, ROW_1)).ok, false);
  assert.equal(parseTracksCsv(csv(ROW_1, ROW_1)).ok, false);
});

test('parseSummaryJson accepts a valid summary and keeps extra fields', () => {
  const result = parseSummaryJson(JSON.stringify(makeSummary({ future_field: 1 })), 'faces');
  assert.equal(result.ok, true);
  assert.equal(result.summary.future_field, 1);
});

test('parseSummaryJson refuses what readers could not handle', () => {
  const bad = [
    ['not json', 'valid JSON'],
    [JSON.stringify([]), 'JSON object'],
    [JSON.stringify(makeSummary({ version: 2 })), 'version'],
    [JSON.stringify(makeSummary({ mode: 'motion' })), 'mode'],
    [JSON.stringify(makeSummary({ video: { width: 0, height: 720, duration: 1 } })), 'video'],
    [JSON.stringify(makeSummary({ sampling: { fps: 0, frames_sampled: 5 } })), 'sampling'],
    [JSON.stringify(makeSummary({ backend: '' })), 'backend'],
    [JSON.stringify(makeSummary({ annotated_video: 'x.mp4' })), 'annotated_video'],
    [JSON.stringify(makeSummary({ counts: { face: -1 } })), 'counts'],
    [JSON.stringify(makeSummary({ tracks: [{ id: 1 }] })), 'each track'],
  ];
  for (const [text, word] of bad) {
    const result = parseSummaryJson(text, 'faces');
    assert.equal(result.ok, false, word);
    assert.match(result.error, new RegExp(word));
  }
});

test('parseSummaryJson refuses a track id that appears twice', () => {
  const dup = makeSummary();
  dup.tracks[1].id = 1;
  assert.match(parseSummaryJson(JSON.stringify(dup), 'faces').error, /twice/);
});

test('checkConsistency passes when the CSV and the summary describe the same tracks', () => {
  const rows = parseTracksCsv(csv(ROW_1, ROW_2, ROW_3)).rows;
  assert.deepEqual(checkConsistency(rows, makeSummary()), { ok: true });
});

test('checkConsistency catches a missing track, a wrong frame count and a wrong label', () => {
  const rows = parseTracksCsv(csv(ROW_1, ROW_2, ROW_3)).rows;

  const fewerTracks = makeSummary();
  fewerTracks.tracks.pop();
  assert.match(checkConsistency(rows, fewerTracks).error, /2 tracks|1 tracks/);

  const wrongFrames = makeSummary();
  wrongFrames.tracks[0].frames = 5;
  assert.match(checkConsistency(rows, wrongFrames).error, /frames 5/);

  const wrongLabel = makeSummary();
  wrongLabel.tracks[0].label = 'person';
  assert.match(checkConsistency(rows, wrongLabel).error, /person/);

  const otherId = makeSummary();
  otherId.tracks[1].id = 9;
  assert.match(checkConsistency(rows, otherId).error, /9|2/);
});
