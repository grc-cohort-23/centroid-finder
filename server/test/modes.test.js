import { test } from 'node:test';
import assert from 'node:assert/strict';
import request from 'supertest';
import express from 'express';
import { getModes, getMode } from '../lib/modes.js';
import { createModesRouter } from '../routes/modes.js';

// --- catalog unit tests ---

test('getModes returns a non-empty array', () => {
  const modes = getModes();
  assert.ok(Array.isArray(modes));
  assert.ok(modes.length > 0);
});

test('every mode has the required fields', () => {
  const REQUIRED = ['id', 'name', 'description', 'speed', 'experimental', 'license', 'params'];
  for (const mode of getModes()) {
    for (const field of REQUIRED) {
      assert.ok(Object.hasOwn(mode, field), `mode ${mode.id} is missing field ${field}`);
    }
    assert.equal(typeof mode.id, 'string');
    assert.equal(typeof mode.name, 'string');
    assert.equal(typeof mode.description, 'string');
    assert.ok(['fast', 'medium', 'slow'].includes(mode.speed), `invalid speed on mode ${mode.id}`);
    assert.equal(typeof mode.experimental, 'boolean');
    assert.ok(Array.isArray(mode.params));
  }
});

test('catalog includes color, motion, faces and click modes', () => {
  const ids = getModes().map((m) => m.id);
  for (const id of ['color', 'motion', 'faces', 'click']) {
    assert.ok(ids.includes(id), `missing mode: ${id}`);
  }
});

test('objects mode is in the catalog with optional classes and confidence params', () => {
  const objects = getModes().find((m) => m.id === 'objects');
  assert.ok(objects, 'objects mode missing from the catalog');
  assert.equal(objects.experimental, true);
  assert.equal(objects.license, 'Apache-2.0');
  const names = objects.params.map((p) => p.name);
  assert.deepEqual(names, ['classes', 'confidence']);
  assert.ok(objects.params.every((p) => p.required === false), 'both objects params are optional');
});

test('animals mode is in the catalog with an optional confidence param and no classes param', () => {
  const animals = getModes().find((m) => m.id === 'animals');
  assert.ok(animals, 'animals mode missing from the catalog');
  assert.equal(animals.experimental, true);
  assert.equal(animals.license, 'Apache-2.0');
  assert.deepEqual(animals.params.map((p) => p.name), ['confidence']);
  assert.equal(animals.params[0].required, false);
});

test('color mode is not experimental', () => {
  const color = getModes().find((m) => m.id === 'color');
  assert.ok(color);
  assert.equal(color.experimental, false);
});

test('color mode has targetColor and threshold params', () => {
  const color = getModes().find((m) => m.id === 'color');
  const names = color.params.map((p) => p.name);
  assert.ok(names.includes('targetColor'));
  assert.ok(names.includes('threshold'));
});

test('threshold param has min 0 and max 441', () => {
  const threshold = getModes()
    .find((m) => m.id === 'color')
    .params.find((p) => p.name === 'threshold');
  assert.equal(threshold.min, 0);
  assert.equal(threshold.max, 441);
});

test('getMode returns the matching mode by id', () => {
  const color = getMode('color');
  assert.ok(color);
  assert.equal(color.id, 'color');
});

test('getMode returns null for an unknown id', () => {
  assert.equal(getMode('unknown'), null);
});

// --- route tests ---

function makeApp(isEnabledFn) {
  const app = express();
  app.use(createModesRouter({ isEnabledFn }));
  return app;
}

test('GET /api/modes returns 404 when modes flag is off', async () => {
  const res = await request(makeApp(() => false)).get('/api/modes');
  assert.equal(res.status, 404);
});

test('GET /api/modes returns 200 with catalog when modes flag is on', async () => {
  const res = await request(makeApp(() => true)).get('/api/modes');
  assert.equal(res.status, 200);
  assert.ok(Array.isArray(res.body));
  assert.ok(res.body.length > 0);
});

test('GET /api/modes catalog response includes color mode', async () => {
  const res = await request(makeApp(() => true)).get('/api/modes');
  const color = res.body.find((m) => m.id === 'color');
  assert.ok(color, 'color mode missing from response');
  assert.equal(color.experimental, false);
});
