import { isUuid } from './validate.js';

/**
 * Creates a Supabase-backed job store with the same interface as createFileJobStore.
 * index.js picks this store when SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY are both set.
 *
 * Column mapping: snake_case in the `jobs` Postgres table, camelCase in JavaScript.
 * See docs/supabase-schema.sql for the table definition and RLS policies.
 *
 * @param {{ client: import('@supabase/supabase-js').SupabaseClient }} opts
 * @returns {{ saveJob, getJob, updateJob, listJobs }}
 */
export function createSupabaseJobStore({ client }) {
  function toRow(job) {
    return {
      id: job.jobId,
      user_id: job.userId ?? null,
      filename: job.video ?? job.filename ?? null,
      target_color: job.targetColor,
      threshold: Number(job.threshold),
      status: job.status,
      result: job.result ?? null,
      error: job.error ?? null,
      created_at: job.createdAt ?? new Date().toISOString(),
    };
  }

  function fromRow(row) {
    return {
      jobId: row.id,
      userId: row.user_id,
      filename: row.filename,
      targetColor: row.target_color,
      threshold: row.threshold,
      status: row.status,
      result: row.result,
      error: row.error,
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    };
  }

  /**
   * Inserts a new job row.
   *
   * @param {{ jobId, status, video?, filename?, targetColor, threshold, userId, createdAt }} job
   * @returns {Promise<void>}
   */
  async function saveJob(job) {
    const { error } = await client.from('jobs').insert(toRow(job));
    if (error) throw new Error(`saveJob failed: ${error.message}`);
  }

  /**
   * Fetches a single job by its UUID.
   * Returns null for a non-UUID id or a row that does not exist.
   *
   * @param {string} jobId
   * @returns {Promise<object|null>}
   */
  async function getJob(jobId) {
    if (!isUuid(jobId)) return null;
    const { data, error } = await client.from('jobs').select('*').eq('id', jobId).single();
    if (error) {
      // PGRST116 = zero rows returned by .single()
      if (error.code === 'PGRST116') return null;
      throw new Error(`getJob failed: ${error.message}`);
    }
    return data ? fromRow(data) : null;
  }

  /**
   * Merges `changes` into an existing job row.
   * Skips silently for a non-UUID id; Supabase already no-ops when the row is missing.
   *
   * @param {string} jobId
   * @param {{ status?, result?, error? }} changes
   * @returns {Promise<void>}
   */
  async function updateJob(jobId, changes) {
    if (!isUuid(jobId)) return;
    const patch = { updated_at: new Date().toISOString() };
    if ('status' in changes) patch.status = changes.status;
    if ('result' in changes) patch.result = changes.result;
    if ('error' in changes) patch.error = changes.error;
    const { error } = await client.from('jobs').update(patch).eq('id', jobId);
    if (error) throw new Error(`updateJob failed: ${error.message}`);
  }

  /**
   * Lists jobs newest first, filtered by userId when given, capped to limit.
   *
   * @param {{ userId?: string, limit?: number }} [opts]
   * @returns {Promise<object[]>}
   */
  async function listJobs({ userId, limit = 100 } = {}) {
    let query = client
      .from('jobs')
      .select('*')
      .order('created_at', { ascending: false })
      .limit(limit);
    if (userId !== undefined) query = query.eq('user_id', userId);
    const { data, error } = await query;
    if (error) throw new Error(`listJobs failed: ${error.message}`);
    return (data ?? []).map(fromRow);
  }

  /**
   * Sets every row with `status = 'processing'` to `status = 'error'` with a
   * short message. Called once on server startup.
   *
   * @returns {Promise<void>}
   */
  async function markStuckJobsAsError() {
    const { error } = await client
      .from('jobs')
      .update({
        status: 'error',
        error: 'The server restarted while this video was processing.',
        updated_at: new Date().toISOString(),
      })
      .eq('status', 'processing');
    if (error) throw new Error(`markStuckJobsAsError failed: ${error.message}`);
  }

  return { saveJob, getJob, updateJob, listJobs, markStuckJobsAsError };
}
