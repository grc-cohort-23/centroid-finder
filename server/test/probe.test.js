import { test } from 'node:test';
import assert from 'node:assert/strict';

const { parseLocation, probeVideo } = await import('../lib/probe.js');

// ---------------------------------------------------------------------------
// parseLocation
// ---------------------------------------------------------------------------

test('parseLocation returns null for undefined', () => {
  assert.equal(parseLocation(undefined), null);
});

test('parseLocation returns null for a garbage string', () => {
  assert.equal(parseLocation('not-a-location'), null);
});

test('parseLocation returns null for an empty string', () => {
  assert.equal(parseLocation(''), null);
});

test('parseLocation parses a lat/lon tag without altitude', () => {
  const result = parseLocation('+47.6062-122.3321/');
  assert.ok(result !== null);
  assert.equal(result.latitude, 47.6062);
  assert.equal(result.longitude, -122.3321);
  assert.equal(result.altitude, null);
});

test('parseLocation parses a lat/lon/alt tag', () => {
  const result = parseLocation('+47.6062-122.3321+012.000/');
  assert.ok(result !== null);
  assert.equal(result.latitude, 47.6062);
  assert.equal(result.longitude, -122.3321);
  assert.equal(result.altitude, 12);
});

test('parseLocation handles negative latitude and positive longitude', () => {
  const result = parseLocation('-33.8688+151.2093/');
  assert.ok(result !== null);
  assert.equal(result.latitude, -33.8688);
  assert.equal(result.longitude, 151.2093);
  assert.equal(result.altitude, null);
});

test('parseLocation handles negative altitude', () => {
  const result = parseLocation('+0.0000+0.0000-100/');
  assert.ok(result !== null);
  assert.equal(result.altitude, -100);
});

test('parseLocation returns null for a string missing the trailing slash', () => {
  assert.equal(parseLocation('+47.6062-122.3321'), null);
});

// ---------------------------------------------------------------------------
// probeVideo
// ---------------------------------------------------------------------------

const makeExecFile = (stdout) => async (_cmd, _args) => ({ stdout });

const FULL_OUTPUT = JSON.stringify({
  streams: [
    {
      codec_type: 'video',
      codec_name: 'h264',
      width: 1920,
      height: 1080,
      r_frame_rate: '30/1',
    },
  ],
  format: {
    filename: '/videos/clip.mp4',
    duration: '10.5',
    size: '1234567',
    bit_rate: '987654',
    tags: {
      creation_time: '2026-01-01T00:00:00.000000Z',
      location: '+47.6062-122.3321/',
    },
  },
});

test('probeVideo returns a VideoMetadata object from normal ffprobe output', async () => {
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(FULL_OUTPUT) });
  assert.equal(meta.filename, 'clip.mp4');
  assert.equal(meta.durationSeconds, 10.5);
  assert.equal(meta.width, 1920);
  assert.equal(meta.height, 1080);
  assert.equal(meta.frameRate, 30);
  assert.equal(meta.videoCodec, 'h264');
  assert.equal(meta.bitRate, 987654);
  assert.equal(meta.sizeBytes, 1234567);
  assert.equal(meta.createdAt, '2026-01-01T00:00:00.000000Z');
  assert.ok(meta.location !== null);
  assert.equal(meta.location.latitude, 47.6062);
  assert.equal(meta.location.longitude, -122.3321);
});

test('probeVideo sets location to null when the tag is absent', async () => {
  const output = JSON.stringify({
    streams: [],
    format: { size: '100', tags: {} },
  });
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(output) });
  assert.equal(meta.location, null);
});

test('probeVideo sets location to null for a garbage location tag', async () => {
  const output = JSON.stringify({
    streams: [],
    format: { size: '100', tags: { location: 'garbage' } },
  });
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(output) });
  assert.equal(meta.location, null);
});

test('probeVideo sets all optional fields to null when streams and format are sparse', async () => {
  const output = JSON.stringify({ streams: [], format: { size: '500' } });
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(output) });
  assert.equal(meta.durationSeconds, null);
  assert.equal(meta.width, null);
  assert.equal(meta.height, null);
  assert.equal(meta.frameRate, null);
  assert.equal(meta.videoCodec, null);
  assert.equal(meta.bitRate, null);
  assert.equal(meta.createdAt, null);
  assert.equal(meta.location, null);
});

test('probeVideo parses fractional frame rate like 30000/1001', async () => {
  const output = JSON.stringify({
    streams: [{ codec_type: 'video', codec_name: 'h264', width: 1280, height: 720, r_frame_rate: '30000/1001' }],
    format: { size: '100' },
  });
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(output) });
  assert.ok(meta.frameRate > 29 && meta.frameRate < 30);
});

test('probeVideo throws when execFileFn rejects', async () => {
  const failExec = async () => { throw new Error('ffprobe not found'); };
  await assert.rejects(
    () => probeVideo('/videos/clip.mp4', { execFileFn: failExec }),
    /ffprobe not found/
  );
});

test('probeVideo tags map contains only string values', async () => {
  const output = JSON.stringify({
    streams: [],
    format: { size: '100', tags: { title: 'my video', track: 1, encoder: 'ffmpeg' } },
  });
  const meta = await probeVideo('/videos/clip.mp4', { execFileFn: makeExecFile(output) });
  for (const v of Object.values(meta.tags)) {
    assert.equal(typeof v, 'string');
  }
  assert.equal('track' in meta.tags, false);
});
