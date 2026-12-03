/**
 * Anonymous session middleware.
 *
 * There are no accounts. The first time a browser calls the server it is given
 * a random UUID in a cookie called `sid`. Every later request carries that
 * cookie, so the server can tell which jobs belong to which browser.
 *
 * Usage:
 *   app.use(createSessionMiddleware({ secure: config.secureCookies }));
 *
 * After the middleware, `req.sessionId` is always a well-formed UUID.
 * The id is never logged.
 */
import { v4 as uuidv4 } from 'uuid';
import { isUuid } from './validate.js';

const SECONDS_PER_DAY = 24 * 60 * 60;

/**
 * Reads one cookie value out of a raw `Cookie` header.
 * Returns `null` when the cookie is missing. No decoding beyond the plain value
 * is needed because the session id is a UUID.
 *
 * @param {string|undefined} header - the raw `Cookie` request header
 * @param {string} name             - cookie name to look for
 * @returns {string|null}
 */
export function readCookie(header, name) {
  if (!header) return null;
  for (const part of header.split(';')) {
    const eq = part.indexOf('=');
    if (eq === -1) continue;
    if (part.slice(0, eq).trim() === name) return part.slice(eq + 1).trim();
  }
  return null;
}

/**
 * Builds the middleware that gives every request a session id.
 *
 * An existing cookie is accepted only if it is a well-formed UUID. Anything
 * else (missing, empty, tampered) gets a fresh id and a new `Set-Cookie`.
 * An accepted cookie is not re-sent, so the 30 days count from first visit.
 *
 * @param {{
 *   cookieName?: string,
 *   maxAgeDays?: number,
 *   secure?: boolean,
 *   newId?: () => string
 * }} [opts]
 *   `newId` is injectable so tests can predict the generated id.
 * @returns {import('express').RequestHandler}
 */
export function createSessionMiddleware({
  cookieName = 'sid',
  maxAgeDays = 30,
  secure = false,
  newId = uuidv4,
} = {}) {
  return function sessionMiddleware(req, res, next) {
    const existing = readCookie(req.headers.cookie, cookieName);
    if (existing && isUuid(existing)) {
      req.sessionId = existing;
      return next();
    }

    const id = newId();
    req.sessionId = id;
    res.cookie(cookieName, id, {
      httpOnly: true,
      sameSite: 'lax',
      path: '/',
      maxAge: maxAgeDays * SECONDS_PER_DAY * 1000, // express wants milliseconds
      secure,
    });
    next();
  };
}
