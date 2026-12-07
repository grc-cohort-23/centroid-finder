import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  BASE_STARTUP_SECONDS,
  DEFAULT_FPS,
  SECONDS_PER_PIXEL,
  estimateProcessingSeconds,
  formatDuration,
} from './timeEstimate.js'

test('estimateProcessingSeconds computes resolution * frames estimate', () => {
  const estimate = estimateProcessingSeconds({
    width: 1920,
    height: 1080,
    durationSeconds: 21.054,
    totalFrames: 631,
  })
  const expected = Math.round(BASE_STARTUP_SECONDS + 1920 * 1080 * 631 * SECONDS_PER_PIXEL)
  assert.equal(estimate, expected)
})

test('estimateProcessingSeconds falls back to resolution * duration * DEFAULT_FPS when totalFrames is absent', () => {
  const estimate = estimateProcessingSeconds({
    width: 640,
    height: 480,
    durationSeconds: 10,
  })
  const expected = Math.round(BASE_STARTUP_SECONDS + 640 * 480 * (10 * DEFAULT_FPS) * SECONDS_PER_PIXEL)
  assert.equal(estimate, expected)
})

test('estimateProcessingSeconds returns null when metadata is incomplete', () => {
  assert.equal(estimateProcessingSeconds(null), null)
  assert.equal(estimateProcessingSeconds({ width: 320, height: 240 }), null)
  assert.equal(estimateProcessingSeconds({ width: 0, height: 240, durationSeconds: 10 }), null)
})

test('formatDuration formats seconds, minutes, and hours cleanly', () => {
  assert.equal(formatDuration(0), '< 1 sec')
  assert.equal(formatDuration(45), '45 sec')
  assert.equal(formatDuration(60), '1 min')
  assert.equal(formatDuration(97), '1 min 37 sec')
  assert.equal(formatDuration(3660), '1 hr 1 min')
})
