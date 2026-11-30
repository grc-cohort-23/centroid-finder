/**
 * Optional authentication middleware.
 *
 * The frontend sends `Authorization: Bearer <Supabase access token>` when signed in.
 * Guests send nothing. A present but invalid token gets a 401 — it is never ignored.
 *
 * Usage:
 *   const auth = createOptionalAuth({ verifyToken });
 *   app.use(auth);
 *
 * After the middleware, `req.user` is either `{ id, email }` or `null` (guest).
 */

/**
 * Builds the middleware. `verifyToken` is the only injectable dependency so
 * tests can pass a fake without touching the network.
 *
 * @param {{ verifyToken: (token: string) => Promise<{ id: string, email: string }> }} opts
 * @returns {import('express').RequestHandler}
 */
export function createOptionalAuth({ verifyToken }) {
  return async function optionalAuth(req, res, next) {
    const authHeader = req.headers.authorization;
    if (!authHeader) {
      req.user = null;
      return next();
    }
    const match = /^Bearer (.+)$/.exec(authHeader);
    if (!match) {
      return res.status(401).json({ error: 'Invalid or expired sign-in' });
    }
    try {
      req.user = await verifyToken(match[1]);
      next();
    } catch {
      // The token was present but rejected — do not reveal the reason
      res.status(401).json({ error: 'Invalid or expired sign-in' });
    }
  };
}

/**
 * Builds a real verifyToken backed by Supabase `auth.getUser`.
 * The token is never logged.
 *
 * @param {import('@supabase/supabase-js').SupabaseClient} supabaseClient
 * @returns {(token: string) => Promise<{ id: string, email: string }>}
 */
export function createSupabaseVerifyToken(supabaseClient) {
  return async function verifyToken(token) {
    const { data, error } = await supabaseClient.auth.getUser(token);
    if (error || !data?.user) throw new Error('Invalid or expired sign-in');
    return { id: data.user.id, email: data.user.email };
  };
}
