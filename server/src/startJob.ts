import path from "node:path";
import { unlink } from "node:fs/promises";
import { v4 as uuidv4 } from "uuid";
import type { JobStore } from "./jobStore.js";
import { buildJarArgs, buildSpeedArgs, runInBackground, statusFromExitCode } from "./jarRunner.js";

// Runs when the last step exits: saves the job as done (with the CSV's URL) or as an error.
// step says which step it was, so the error message tells us where it went wrong.
export async function finishJob(
    store: JobStore,
    jobId: string,
    code: number | null,
    step: string = "processing video"
): Promise<void> {
    if (statusFromExitCode(code) === "done") {
        // the URL the client can open, because express.static serves the results folder at /results
        await store.markDone(jobId, `/results/${jobId}.csv`);
    } else if (code === null) {
        await store.markError(jobId, `Error ${step}: the JAR could not start`);
    } else {
        await store.markError(jobId, `Error ${step}: the JAR exited with code ${code}`);
    }
}

// Deletes a file we don't need anymore. If that fails (like it's already gone), it's fine.
function deleteQuietly(filePath: string): void {
    unlink(filePath).catch(() => {});
}

// The paths startJob needs (the real server gets them from .env)
export type JobSettings = {
    jarPath: string;
    videosDir: string;
    resultsDir: string;
};

// Starts processing a video: saves the job as processing, starts the JAR in the background,
// and gives back the jobId right away, without waiting for the JAR to finish.
// It runs two steps, one after the other:
//   1. the JAR finds the centroids and writes <jobId>-raw.csv (seconds,x,y)
//   2. SpeedDirectionApp (also in the JAR) adds speed and direction and writes <jobId>.csv
// run is runInBackground in the real server, and a fake one in tests.
export async function startJob(
    store: JobStore,
    settings: JobSettings,
    filename: string,
    targetColor: string,
    threshold: number,
    run: typeof runInBackground = runInBackground
): Promise<string> {
    const jobId = uuidv4();
    await store.createJob(jobId, filename, targetColor, threshold);

    const rawCsv = path.join(settings.resultsDir, `${jobId}-raw.csv`);
    const finalCsv = path.join(settings.resultsDir, `${jobId}.csv`);

    const jarArgs = buildJarArgs(
        settings.jarPath,
        path.join(settings.videosDir, filename),
        rawCsv,
        targetColor,
        String(threshold)
    );

    // if saving the result fails (like Neon is down), log it instead of crashing the server
    const saveResult = (code: number | null, step?: string) => {
        finishJob(store, jobId, code, step).catch((error) => console.error("Could not save the job's result:", error));
    };

    // step 1: find the centroids
    run("java", jarArgs, (code) => {
        // the JAR failed: save the error and skip step 2
        if (statusFromExitCode(code) !== "done") {
            saveResult(code);
            return;
        }
        // step 2: add speed and direction, then save the job as done (or as an error)
        run("java", buildSpeedArgs(settings.jarPath, rawCsv, finalCsv), (speedCode) => {
            saveResult(speedCode, "adding speed and direction");
            // the raw CSV was only a middle step, so delete it once the final CSV is made
            // (if step 2 failed, we keep it, to help find the problem)
            if (statusFromExitCode(speedCode) === "done") {
                deleteQuietly(rawCsv);
            }
        });
    });

    return jobId;
}
