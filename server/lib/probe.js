import { execFile as nodeExecFile } from 'child_process';
import { promisify } from 'util';
import path from 'path';

const execFileAsync = promisify(nodeExecFile);

/**
 * Parses an ISO 6709 location tag (such as `+47.6062-122.3321/` or
 * `+47.6062-122.3321+012.000/`) into coordinates.
 * Returns null for any malformed or absent string.
 *
 * @param {string|undefined} tag
 * @returns {{ latitude: number, longitude: number, altitude: number|null } | null}
 */
export function parseLocation(tag) {
  if (typeof tag !== 'string') return null;
  const match = /^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)?\/+$/.exec(tag.trim());
  if (!match) return null;
  const latitude = Number(match[1]);
  const longitude = Number(match[2]);
  const altitude = match[3] != null ? Number(match[3]) : null;
  if (!isFinite(latitude) || !isFinite(longitude)) return null;
  if (altitude !== null && !isFinite(altitude)) return null;
  return { latitude, longitude, altitude };
}

/**
 * Runs ffprobe on `filePath` and returns a VideoMetadata object.
 * Missing fields are null; they are never fabricated.
 *
 * The injectable `execFileFn` accepts the same arguments as Node's promisified
 * `execFile` and must return `{ stdout }`. Pass a fake in tests so no real ffprobe
 * is needed.
 *
 * @param {string} filePath - absolute path to the video file
 * @param {{ execFileFn?: Function }} [opts]
 * @returns {Promise<object>} VideoMetadata as defined in TASKS.md Section 2
 */
export async function probeVideo(filePath, { execFileFn = execFileAsync } = {}) {
  const args = [
    '-v', 'error',
    '-print_format', 'json',
    '-show_format',
    '-show_streams',
    filePath,
  ];

  const { stdout } = await execFileFn('ffprobe', args);
  const result = JSON.parse(stdout);

  const format = result.format ?? {};
  const videoStream = (result.streams ?? []).find((s) => s.codec_type === 'video');
  const rawTags = format.tags ?? {};

  // Only propagate string values into the public tags map
  const tags = {};
  for (const [k, v] of Object.entries(rawTags)) {
    if (typeof v === 'string') tags[k] = v;
  }

  // "30000/1001" and "30/1" are both valid r_frame_rate values
  let frameRate = null;
  if (videoStream?.r_frame_rate) {
    const parts = videoStream.r_frame_rate.split('/').map(Number);
    if (parts.length === 2 && parts[1] !== 0) {
      frameRate = Math.round((parts[0] / parts[1]) * 100) / 100;
    }
  }

  return {
    filename: path.basename(filePath),
    durationSeconds: format.duration != null ? Number(format.duration) : null,
    width: videoStream?.width ?? null,
    height: videoStream?.height ?? null,
    frameRate,
    videoCodec: videoStream?.codec_name ?? null,
    bitRate: format.bit_rate != null ? parseInt(format.bit_rate, 10) : null,
    sizeBytes: parseInt(format.size, 10),
    createdAt: rawTags.creation_time ?? null,
    location: parseLocation(rawTags.location),
    tags,
  };
}
