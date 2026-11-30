import { mkdir } from 'fs/promises';
import { config } from './config.js';
import { createFileJobStore } from './lib/jobStore.js';
import { createSupabaseJobStore } from './lib/supabaseJobStore.js';
import { createSupabaseVerifyToken } from './lib/auth.js';
import { createApp } from './app.js';

let store;
let verifyToken;

if (config.supabaseUrl && config.supabaseServiceRoleKey) {
  const { createClient } = await import('@supabase/supabase-js');
  const client = createClient(config.supabaseUrl, config.supabaseServiceRoleKey);
  store = createSupabaseJobStore({ client });
  verifyToken = createSupabaseVerifyToken(client);
} else {
  await mkdir(config.jobsDir, { recursive: true });
  store = createFileJobStore({ jobsDir: config.jobsDir });
}

await mkdir(config.resultsDir, { recursive: true });

await store.markStuckJobsAsError();

const app = createApp({ store, verifyToken });
app.listen(config.port, () => {
  console.log(`Server running on port ${config.port}`);
});
