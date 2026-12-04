import { mkdir } from 'fs/promises';
import { config } from './config.js';
import { createFileJobStore } from './lib/jobStore.js';
import { createApp } from './app.js';

// All three folders may be missing on a fresh clone with no .env; the video list and uploads need
// the videos one too, and would answer 500 without it.
await mkdir(config.videosDir, { recursive: true });
await mkdir(config.jobsDir, { recursive: true });
await mkdir(config.resultsDir, { recursive: true });

const store = createFileJobStore({ jobsDir: config.jobsDir });
await store.markStuckJobsAsError();

const app = createApp({ store });
app.listen(config.port, () => {
  console.log(`Server running on port ${config.port}`);
});
