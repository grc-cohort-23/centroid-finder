const fs = require("fs/promises");
const os = require("os");
const path = require("path");
const { randomUUID } = require("crypto");

const { JobStore } = require("../src/services");
const {
  createCacheKey,
  findCachedResult,
} = require("../src/resultCache");

let tempDir;
let videosDir;
let resultsDir;
let jobsDir;
let videoPath;
let jobStore;

beforeEach(async () => {
  tempDir = await fs.mkdtemp(
    path.join(os.tmpdir(), "cache-test-")
  );

  videosDir = path.join(tempDir, "videos");
  resultsDir = path.join(tempDir, "results");
  jobsDir = path.join(tempDir, "jobs");

  await Promise.all([
    fs.mkdir(videosDir),
    fs.mkdir(resultsDir),
    fs.mkdir(jobsDir),
  ]);

  videoPath = path.join(videosDir, "ensantina.mp4");

  await fs.writeFile(videoPath, "fake video");

  jobStore = new JobStore(jobsDir);
});

afterEach(async () => {
  await fs.rm(tempDir, {
    recursive: true,
    force: true,
  });
});

// Generate a cache key using the test video's settings.
async function makeKey(
  targetColor = "5C0005",
  threshold = 80,
  interval
) {
  return createCacheKey({
    videoPath,
    targetColor,
    threshold,
    interval,
  });
}

// Create a previous processing job for cache lookup tests.
async function saveJob({
  cacheKey,
  status = "done",
  createCsv = true,
}) {
  const jobId = randomUUID();

  await jobStore.save(jobId, {
    status,
    cacheKey,
    video: "ensantina.mp4",
    targetColor: "5C0005",
    threshold: 80,
    result: `/results/${jobId}.csv`,
  });

  if (createCsv) {
    await fs.writeFile(
      path.join(resultsDir, `${jobId}.csv`),
      "0.000,10,20\n1.000,11,21\n"
    );
  }

  return jobId;
}

describe("Cache key generation", () => {
  test("identical settings generate the same key", async () => {
    expect(await makeKey()).toBe(await makeKey());
  });

  test("color capitalization does not change the key", async () => {
    expect(await makeKey("5C0005")).toBe(
      await makeKey("#5c0005")
    );
  });

  test("changing color changes the key", async () => {
    expect(await makeKey("5C0005")).not.toBe(
      await makeKey("FFFFFF")
    );
  });

  test("changing threshold changes the key", async () => {
    expect(await makeKey("5C0005", 80)).not.toBe(
      await makeKey("5C0005", 100)
    );
  });

    test("changing the sampling interval changes the key", async () => {
    expect(await makeKey("5C0005", 80, 1)).not.toBe(
      await makeKey("5C0005", 80, 0.5)
    );
  });

  test("no interval means the same key as a 1 second interval", async () => {
    expect(await makeKey("5C0005", 80)).toBe(
      await makeKey("5C0005", 80, 1)
    );
  });

  test("changing video contents changes the key", async () => {
    const first = await makeKey();

    await fs.writeFile(videoPath, "updated video");

    expect(await makeKey()).not.toBe(first);
  });
});

describe("Cached result lookup", () => {
  test("finds a completed matching result", async () => {
    const cacheKey = await makeKey();
    const jobId = await saveJob({ cacheKey });

    const cached = await findCachedResult(
      jobStore,
      resultsDir,
      cacheKey
    );

    expect(cached).toEqual({
      jobId,
      result: `/results/${jobId}.csv`,
    });
  });

  test("returns null when no cached result exists", async () => {
    const cached = await findCachedResult(
      jobStore,
      resultsDir,
      await makeKey()
    );

    expect(cached).toBeNull();
  });

  test("ignores failed jobs", async () => {
    const cacheKey = await makeKey();

    await saveJob({
      cacheKey,
      status: "error",
    });

    expect(
      await findCachedResult(
        jobStore,
        resultsDir,
        cacheKey
      )
    ).toBeNull();
  });

  test("ignores unfinished jobs", async () => {
    const cacheKey = await makeKey();

    await saveJob({
      cacheKey,
      status: "processing",
    });

    expect(
      await findCachedResult(
        jobStore,
        resultsDir,
        cacheKey
      )
    ).toBeNull();
  });

  test("ignores missing CSV files", async () => {
    const cacheKey = await makeKey();

    await saveJob({
      cacheKey,
      createCsv: false,
    });

    expect(
      await findCachedResult(
        jobStore,
        resultsDir,
        cacheKey
      )
    ).toBeNull();
  });

  test("ignores results with different settings", async () => {
    await saveJob({
      cacheKey: await makeKey("5C0005", 80),
    });

    expect(
      await findCachedResult(
        jobStore,
        resultsDir,
        await makeKey("5C0005", 100)
      )
    ).toBeNull();
  });
});