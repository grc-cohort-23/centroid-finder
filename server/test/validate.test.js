import { test } from 'node:test';
import assert from 'node:assert/strict';
import { isSafeFilename, isValidColor, isValidThreshold, isUuid, isValidBox, isValidClasses, isValidConfidence, isValidLine, COCO_CLASS_NAMES } from '../lib/validate.js';

// --- isSafeFilename ---

test('isSafeFilename accepts .mp4', () => {
  assert.ok(isSafeFilename('ball.mp4'));
});

test('isSafeFilename accepts .mov', () => {
  assert.ok(isSafeFilename('clip.mov'));
});

test('isSafeFilename accepts .avi', () => {
  assert.ok(isSafeFilename('clip.avi'));
});

test('isSafeFilename accepts .mkv', () => {
  assert.ok(isSafeFilename('clip.mkv'));
});

test('isSafeFilename accepts .webm', () => {
  assert.ok(isSafeFilename('clip.webm'));
});

test('isSafeFilename rejects wrong extension', () => {
  assert.ok(!isSafeFilename('video.exe'));
});

test('isSafeFilename rejects no extension', () => {
  assert.ok(!isSafeFilename('video'));
});

test('isSafeFilename rejects dot-file', () => {
  assert.ok(!isSafeFilename('.env'));
});

test('isSafeFilename rejects dot-file with video extension', () => {
  assert.ok(!isSafeFilename('.mp4'));
});

test('isSafeFilename rejects path traversal with ..', () => {
  assert.ok(!isSafeFilename('../etc/passwd'));
});

test('isSafeFilename rejects bare ..', () => {
  assert.ok(!isSafeFilename('..'));
});

test('isSafeFilename rejects bare .', () => {
  assert.ok(!isSafeFilename('.'));
});

test('isSafeFilename rejects empty string', () => {
  assert.ok(!isSafeFilename(''));
});

test('isSafeFilename rejects path with forward slash', () => {
  assert.ok(!isSafeFilename('videos/ball.mp4'));
});

test('isSafeFilename rejects path with backslash', () => {
  assert.ok(!isSafeFilename('videos\\ball.mp4'));
});

// --- isValidColor ---

test('isValidColor accepts lowercase 6-char hex', () => {
  assert.ok(isValidColor('ff0000'));
});

test('isValidColor accepts uppercase 6-char hex', () => {
  assert.ok(isValidColor('FF0000'));
});

test('isValidColor accepts mixed case hex', () => {
  assert.ok(isValidColor('570D0E'));
});

test('isValidColor rejects 5-char string', () => {
  assert.ok(!isValidColor('ff000'));
});

test('isValidColor rejects non-hex characters', () => {
  assert.ok(!isValidColor('zz0000'));
});

test('isValidColor rejects empty string', () => {
  assert.ok(!isValidColor(''));
});

// --- isValidThreshold ---

test('isValidThreshold accepts 0', () => {
  assert.ok(isValidThreshold('0'));
});

test('isValidThreshold accepts 120', () => {
  assert.ok(isValidThreshold('120'));
});

test('isValidThreshold accepts 441 (max RGB distance)', () => {
  assert.ok(isValidThreshold('441'));
});

test('isValidThreshold rejects 442', () => {
  assert.ok(!isValidThreshold('442'));
});

test('isValidThreshold rejects decimal', () => {
  assert.ok(!isValidThreshold('12.5'));
});

test('isValidThreshold rejects letters', () => {
  assert.ok(!isValidThreshold('abc'));
});

test('isValidThreshold rejects empty string', () => {
  assert.ok(!isValidThreshold(''));
});

// --- isUuid ---

test('isUuid accepts a valid UUID', () => {
  assert.ok(isUuid('550e8400-e29b-41d4-a716-446655440000'));
});

test('isUuid rejects string without dashes', () => {
  assert.ok(!isUuid('550e8400e29b41d4a716446655440000'));
});

test('isUuid rejects a short random string', () => {
  assert.ok(!isUuid('abc123'));
});

// --- isValidBox ---

test('isValidBox accepts a well-formed x,y,w,h string', () => {
  assert.ok(isValidBox('10,20,50,80'));
});

test('isValidBox accepts negative x and y', () => {
  assert.ok(isValidBox('-5,0,10,10'));
});

test('isValidBox accepts w=1 and h=1', () => {
  assert.ok(isValidBox('0,0,1,1'));
});

test('isValidBox rejects w=0', () => {
  assert.ok(!isValidBox('0,0,0,10'));
});

test('isValidBox rejects h=0', () => {
  assert.ok(!isValidBox('0,0,10,0'));
});

test('isValidBox rejects negative w', () => {
  assert.ok(!isValidBox('0,0,-1,10'));
});

test('isValidBox rejects too few parts', () => {
  assert.ok(!isValidBox('10,20,50'));
});

test('isValidBox rejects too many parts', () => {
  assert.ok(!isValidBox('10,20,50,80,90'));
});

test('isValidBox rejects non-integer values', () => {
  assert.ok(!isValidBox('10.5,20,50,80'));
});

test('isValidBox rejects non-string input', () => {
  assert.ok(!isValidBox(42));
  assert.ok(!isValidBox(null));
  assert.ok(!isValidBox(undefined));
});

// --- isValidClasses ---

test('isValidClasses accepts one or several COCO class names, including names with spaces', () => {
  assert.ok(isValidClasses('person'));
  assert.ok(isValidClasses('person,car'));
  assert.ok(isValidClasses('person, traffic light , hot dog'));
});

test('isValidClasses rejects an empty list, an empty entry and characters outside letters, digits, spaces and hyphens', () => {
  for (const bad of ['', '   ', 'person,', ',car', 'person,,car', 'car;rm -rf', 'a$b', 'a/b', 'a&b', 'car_wash', 'cat\nperson']) {
    assert.ok(!isValidClasses(bad), JSON.stringify(bad));
  }
});

test('isValidClasses matches names the way the processor does: case, underscores and hyphens', () => {
  assert.ok(isValidClasses('PERSON'));
  assert.ok(isValidClasses('Traffic_Light'));
  assert.ok(isValidClasses('traffic-light, HOT DOG'));
  assert.ok(isValidClasses(' sports_ball '));
});

test('COCO_CLASS_NAMES has the 80 classes', () => {
  assert.equal(COCO_CLASS_NAMES.size, 80);
  for (const name of ['person', 'traffic light', 'cell phone', 'toothbrush']) {
    assert.ok(COCO_CLASS_NAMES.has(name), name);
  }
});

test('isValidClasses rejects class names not in the COCO catalog', () => {
  assert.ok(!isValidClasses('dragon'));
  assert.ok(!isValidClasses('person,dragon'));
  assert.ok(!isValidClasses('unicorn,car'));
});

test('isValidClasses rejects non-string input, such as a repeated query parameter', () => {
  assert.ok(!isValidClasses(['person', 'car']));
  assert.ok(!isValidClasses(undefined));
  assert.ok(!isValidClasses(null));
  assert.ok(!isValidClasses(42));
});

// --- isValidConfidence ---

test('isValidConfidence accepts numbers above 0 up to and including 1', () => {
  for (const good of ['0.4', '0.01', '1', '1.0', '.5', '5e-1']) {
    assert.ok(isValidConfidence(good), good);
  }
});

test('isValidConfidence rejects 0, negatives, values above 1 and non-numbers', () => {
  for (const bad of ['0', '0.0', '-0.1', '1.01', '2', 'high', 'NaN', 'Infinity', '']) {
    assert.ok(!isValidConfidence(bad), JSON.stringify(bad));
  }
});

test('isValidConfidence rejects non-string input', () => {
  assert.ok(!isValidConfidence(0.5));
  assert.ok(!isValidConfidence(['0.5']));
  assert.ok(!isValidConfidence(undefined));
});

// --- isValidLine ---

test('isValidLine accepts four whole numbers as x1,y1,x2,y2 with two different points', () => {
  assert.ok(isValidLine('0,60,120,60'));
  assert.ok(isValidLine('60,0,60,119'));
  assert.ok(isValidLine('-5,0,100,100'));
  assert.ok(isValidLine('0,0,1,0'));
});

test('isValidLine rejects lines where both points are the same', () => {
  assert.ok(!isValidLine('60,60,60,60'));
  assert.ok(!isValidLine('0,0,0,0'));
});

test('isValidLine rejects wrong number of parts, non-integers and non-strings', () => {
  for (const bad of ['0,60,120', '0,60,120,60,10', '0.5,60,120,60', 'a,b,c,d', '', 42, null, undefined]) {
    assert.ok(!isValidLine(bad), JSON.stringify(bad));
  }
});
