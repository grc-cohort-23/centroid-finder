import { test } from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import supertest from 'supertest';
import { createSessionMiddleware, readCookie } from '../lib/session.js';

const FIXED_ID = '33333333-3333-4333-8333-333333333333';
const OTHER_ID = '44444444-4444-4444-8444-444444444444';

/** An app whose only route echoes the session id the middleware attached. */
function makeApp(opts = {}) {
  const app = express();
  app.use(createSessionMiddleware({ newId: () => FIXED_ID, ...opts }));
  app.get('/whoami', (req, res) => res.json({ sessionId: req.sessionId }));
  return app;
}

test('readCookie finds a cookie among several', () => {
  assert.equal(readCookie('a=1; sid=abc; b=2', 'sid'), 'abc');
});

test('readCookie returns null when the cookie or the header is missing', () => {
  assert.equal(readCookie('a=1; b=2', 'sid'), null);
  assert.equal(readCookie(undefined, 'sid'), null);
});

test('a first visit gets a new id and a cookie with the right flags', async () => {
  const res = await supertest(makeApp()).get('/whoami');
  assert.equal(res.body.sessionId, FIXED_ID);
  const cookie = res.headers['set-cookie'][0];
  assert.ok(cookie.startsWith(`sid=${FIXED_ID}`));
  assert.match(cookie, /HttpOnly/);
  assert.match(cookie, /SameSite=Lax/);
  assert.match(cookie, /Path=\//);
  assert.match(cookie, /Max-Age=2592000/); // 30 days in seconds
  assert.doesNotMatch(cookie, /Secure/);
});

test('the cookie is marked Secure when secure is true', async () => {
  const res = await supertest(makeApp({ secure: true })).get('/whoami');
  assert.match(res.headers['set-cookie'][0], /Secure/);
});

test('a valid existing cookie is kept and not set again', async () => {
  const res = await supertest(makeApp()).get('/whoami').set('Cookie', `sid=${OTHER_ID}`);
  assert.equal(res.body.sessionId, OTHER_ID);
  assert.equal(res.headers['set-cookie'], undefined);
});

test('a cookie that is not a UUID is replaced', async () => {
  const res = await supertest(makeApp()).get('/whoami').set('Cookie', 'sid=not-a-uuid');
  assert.equal(res.body.sessionId, FIXED_ID);
  assert.ok(res.headers['set-cookie'][0].startsWith(`sid=${FIXED_ID}`));
});

test('cookieName and maxAgeDays can be changed', async () => {
  const res = await supertest(makeApp({ cookieName: 'visitor', maxAgeDays: 1 })).get('/whoami');
  const cookie = res.headers['set-cookie'][0];
  assert.ok(cookie.startsWith(`visitor=${FIXED_ID}`));
  assert.match(cookie, /Max-Age=86400/);
});
