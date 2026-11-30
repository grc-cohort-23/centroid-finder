import { test } from 'node:test';
import assert from 'node:assert/strict';

const { createSupabaseJobStore } = await import('../lib/supabaseJobStore.js');

// ---------------------------------------------------------------------------
// Fake Supabase client
// ---------------------------------------------------------------------------

/**
 * Builds a minimal Supabase client fake. `responseFactory` is called with the
 * accumulated query description when the builder is awaited, and should return
 * `{ data, error }`.
 *
 * @param {(q: object) => { data: any, error: any }} responseFactory
 */
function makeClient(responseFactory) {
  return {
    _calls: [],
    from(_table) {
      const q = { filters: {} };
      const proxy = {
        insert(row) { q.operation = 'insert'; q.row = row; return proxy; },
        select(cols) { q.operation = 'select'; q.cols = cols; return proxy; },
        update(changes) { q.operation = 'update'; q.changes = changes; return proxy; },
        eq(col, val) { q.filters[col] = val; return proxy; },
        order(col, opts) { q.order = { col, opts }; return proxy; },
        limit(n) { q.limit = n; return proxy; },
        single() { q.single = true; return proxy; },
        then(onFulfilled, onRejected) {
          return Promise.resolve(responseFactory(q)).then(onFulfilled, onRejected);
        },
      };
      return proxy;
    },
  };
}

const ok = (data) => ({ data, error: null });
const fail = (message, code) => ({ data: null, error: { message, code } });
const notFound = () => fail('no rows found', 'PGRST116');

const BASE = '00000000-0000-4000-8000-00000000000';
const makeJob = (n, overrides = {}) => ({
  jobId: `${BASE}${n}`,
  status: 'processing',
  video: 'clip.mp4',
  targetColor: 'ff0000',
  threshold: '50',
  userId: null,
  createdAt: `2026-01-01T00:0${n}:00.000Z`,
  ...overrides,
});

// ---------------------------------------------------------------------------
// saveJob
// ---------------------------------------------------------------------------

test('saveJob inserts a row in snake_case', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok(null); });
  const store = createSupabaseJobStore({ client });

  await store.saveJob(makeJob(0));

  assert.equal(captured.operation, 'insert');
  assert.equal(captured.row.id, `${BASE}0`);
  assert.equal(captured.row.filename, 'clip.mp4');
  assert.equal(captured.row.target_color, 'ff0000');
  assert.equal(captured.row.threshold, 50);
  assert.equal(captured.row.status, 'processing');
  assert.equal(captured.row.user_id, null);
  assert.ok(captured.row.created_at);
});

test('saveJob throws when Supabase returns an error', async () => {
  const client = makeClient(() => fail('duplicate key'));
  const store = createSupabaseJobStore({ client });
  await assert.rejects(
    () => store.saveJob(makeJob(1)),
    /saveJob failed: duplicate key/
  );
});

// ---------------------------------------------------------------------------
// getJob
// ---------------------------------------------------------------------------

test('getJob returns null for a non-UUID id without calling the client', async () => {
  const client = makeClient(() => { throw new Error('should not be called'); });
  const store = createSupabaseJobStore({ client });
  assert.equal(await store.getJob('not-a-uuid'), null);
});

test('getJob returns null when Supabase reports no rows (PGRST116)', async () => {
  const client = makeClient(() => notFound());
  const store = createSupabaseJobStore({ client });
  assert.equal(await store.getJob(`${BASE}2`), null);
});

test('getJob converts a row to camelCase', async () => {
  const row = {
    id: `${BASE}3`,
    user_id: null,
    filename: 'clip.mp4',
    target_color: 'ff0000',
    threshold: 50,
    status: 'done',
    result: '/results/abc.csv',
    error: null,
    created_at: '2026-01-01T00:00:00.000Z',
    updated_at: '2026-01-01T00:01:00.000Z',
  };
  const client = makeClient(() => ok(row));
  const store = createSupabaseJobStore({ client });
  const job = await store.getJob(`${BASE}3`);

  assert.equal(job.jobId, `${BASE}3`);
  assert.equal(job.filename, 'clip.mp4');
  assert.equal(job.targetColor, 'ff0000');
  assert.equal(job.threshold, 50);
  assert.equal(job.status, 'done');
  assert.equal(job.result, '/results/abc.csv');
  assert.equal(job.createdAt, '2026-01-01T00:00:00.000Z');
  assert.equal(job.updatedAt, '2026-01-01T00:01:00.000Z');
});

test('getJob throws on a real Supabase error', async () => {
  const client = makeClient(() => fail('connection refused'));
  const store = createSupabaseJobStore({ client });
  await assert.rejects(
    () => store.getJob(`${BASE}4`),
    /getJob failed: connection refused/
  );
});

// ---------------------------------------------------------------------------
// updateJob
// ---------------------------------------------------------------------------

test('updateJob skips a non-UUID id without calling the client', async () => {
  const client = makeClient(() => { throw new Error('should not be called'); });
  const store = createSupabaseJobStore({ client });
  await assert.doesNotReject(() => store.updateJob('not-a-uuid', { status: 'done' }));
});

test('updateJob sends only the changed fields plus updated_at', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok(null); });
  const store = createSupabaseJobStore({ client });

  await store.updateJob(`${BASE}5`, { status: 'done', result: '/results/x.csv' });

  assert.equal(captured.operation, 'update');
  assert.equal(captured.changes.status, 'done');
  assert.equal(captured.changes.result, '/results/x.csv');
  assert.ok(captured.changes.updated_at);
  assert.equal(captured.filters.id, `${BASE}5`);
  assert.equal('error' in captured.changes, false);
});

test('updateJob throws when Supabase returns an error', async () => {
  const client = makeClient(() => fail('timeout'));
  const store = createSupabaseJobStore({ client });
  await assert.rejects(
    () => store.updateJob(`${BASE}6`, { status: 'error', error: 'oops' }),
    /updateJob failed: timeout/
  );
});

// ---------------------------------------------------------------------------
// listJobs
// ---------------------------------------------------------------------------

test('listJobs converts rows to camelCase', async () => {
  const rows = [
    { id: `${BASE}7`, user_id: null, filename: 'a.mp4', target_color: 'ff0000', threshold: 50,
      status: 'done', result: '/results/a.csv', error: null,
      created_at: '2026-01-01T00:02:00.000Z', updated_at: '2026-01-01T00:03:00.000Z' },
  ];
  const client = makeClient(() => ok(rows));
  const store = createSupabaseJobStore({ client });
  const jobs = await store.listJobs();

  assert.equal(jobs.length, 1);
  assert.equal(jobs[0].jobId, `${BASE}7`);
  assert.equal(jobs[0].targetColor, 'ff0000');
});

test('listJobs filters by userId', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok([]); });
  const store = createSupabaseJobStore({ client });

  await store.listJobs({ userId: 'user-abc' });

  assert.equal(captured.filters.user_id, 'user-abc');
});

test('listJobs does not filter when userId is omitted', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok([]); });
  const store = createSupabaseJobStore({ client });

  await store.listJobs();

  assert.equal('user_id' in captured.filters, false);
});

test('listJobs passes limit to the query', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok([]); });
  const store = createSupabaseJobStore({ client });

  await store.listJobs({ limit: 25 });

  assert.equal(captured.limit, 25);
});

test('listJobs throws when Supabase returns an error', async () => {
  const client = makeClient(() => fail('permission denied'));
  const store = createSupabaseJobStore({ client });
  await assert.rejects(
    () => store.listJobs({ userId: 'u' }),
    /listJobs failed: permission denied/
  );
});

// ---------------------------------------------------------------------------
// markStuckJobsAsError
// ---------------------------------------------------------------------------

test('markStuckJobsAsError sends an update with status=error filtered by processing', async () => {
  let captured;
  const client = makeClient((q) => { captured = q; return ok(null); });
  const store = createSupabaseJobStore({ client });

  await store.markStuckJobsAsError();

  assert.equal(captured.operation, 'update');
  assert.equal(captured.changes.status, 'error');
  assert.ok(captured.changes.error.includes('server restarted'));
  assert.ok(captured.changes.updated_at);
  assert.equal(captured.filters.status, 'processing');
});

test('markStuckJobsAsError throws when Supabase returns an error', async () => {
  const client = makeClient(() => fail('connection lost'));
  const store = createSupabaseJobStore({ client });
  await assert.rejects(
    () => store.markStuckJobsAsError(),
    /markStuckJobsAsError failed: connection lost/
  );
});
