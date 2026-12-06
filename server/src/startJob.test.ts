import { describe, it, expect } from "vitest";
import { existsSync } from "node:fs";
import { mkdtemp, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import path from "node:path";
import { FakeJobStore } from "./fakeJobStore.js";
import { finishJob, startJob, startTwoColorJob } from "./startJob.js";


describe("finishJob", () => {
    it("marks the job done with the result URL when the exit code is 0", async () => {
        // Arrange: a job that is still processing
        const store = new FakeJobStore();
        await store.createJob("job-1", "intro.mp4", "ff0000", 120);

        // Act: the JAR exited with 0
        await finishJob(store, "job-1", 0);

        // Assert
        const job = await store.findJob("job-1");
        expect(job?.status).toBe("done");
        expect(job?.result).toBe("/results/job-1.csv");
    });

    it("marks the job as an error when the exit code is 1", async () => {
        // Arrange: a job that is still processing
        const store = new FakeJobStore();
        await store.createJob("job-1", "intro.mp4", "ff0000", 120);

        // Act: the JAR exited with 1
        await finishJob(store, "job-1", 1);

        // Assert
        const job = await store.findJob("job-1");
        expect(job?.status).toBe("error");
        expect(job?.error).not.toBeNull();

    });

    it("marks the job as an error when the JAR couldn't start", async () => {
        // Arrange: a job that is still processing
        const store = new FakeJobStore();
        await store.createJob("job-1", "intro.mp4", "ff0000", 120);

        // Act: the JAR couldn't start
        await finishJob(store, "job-1", null);

        // Assert
        const job = await store.findJob("job-1");
        expect(job?.status).toBe("error");
        expect(job?.error).not.toBeNull();
    });
});

describe("finishJob step names", () => {
    it("says which step failed in the error message", async () => {
        // Arrange: a job that is still processing
        const store = new FakeJobStore();
        await store.createJob("job-1", "intro.mp4", "ff0000", 120);

        // Act: the speed step exited with 2
        await finishJob(store, "job-1", 2, "adding speed and direction");

        // Assert
        const job = await store.findJob("job-1");
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error adding speed and direction: the JAR exited with code 2");
    });
});

// One call to the fake runner: what it ran, and the onExit it was given
type FakeRunCall = {
    command: string;
    args: string[];
    onExit: (code: number | null) => void;
};

// Makes a fake runner that remembers every call instead of starting java.
// The test calls onExit itself, to pretend a program finished.
function makeFakeRun() {
    const calls: FakeRunCall[] = [];
    const run = (command: string, args: string[], onExit: (code: number | null) => void) => {
        calls.push({ command, args, onExit });
    };
    // gives back call number i (0 = the first), or fails the test if it never happened
    const call = (i: number): FakeRunCall => {
        const found = calls[i];
        if (found === undefined) {
            throw new Error(`run was not called ${i + 1} time(s)`);
        }
        return found;
    };
    return { calls, run, call };
}

// Waits a moment, so finishJob (which runs in the background) has time to save the job
function waitForSave(): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, 0));
}

// Waits until the file is gone (deleting runs in the background), for at most about 1 second
async function waitUntilDeleted(filePath: string): Promise<void> {
    for (let i = 0; i < 100 && existsSync(filePath); i++) {
        await new Promise((resolve) => setTimeout(resolve, 10));
    }
}

describe("startJob", () => {
    // the folders and JAR path the real server would get from .env
    const settings = {
        jarPath: "/jars/videoprocessor.jar",
        videosDir: "/videos",
        resultsDir: "/results-folder",
    };

    it("saves the job as processing and starts the JAR with the right arguments", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();

        // Act
        const jobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fake.run);

        // Assert: the job was saved as processing
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("processing");

        // Assert: only the JAR was started (step 2 waits for it), writing the raw CSV
        expect(fake.calls.length).toBe(1);
        expect(fake.call(0).command).toBe("java");
        expect(fake.call(0).args).toEqual([
            "-jar", "/jars/videoprocessor.jar",
            "/videos/intro.mp4",
            `/results-folder/${jobId}-raw.csv`,
            "ff0000", "120",
        ]);
    });

    it("runs SpeedDirectionApp after the JAR succeeds, then marks the job done", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fake.run);

        // Act: the JAR finishes, then the speed step finishes
        fake.call(0).onExit(0);
        fake.call(1).onExit(0);
        await waitForSave();

        // Assert: step 2 read the raw CSV and wrote the final CSV
        expect(fake.call(1).command).toBe("java");
        expect(fake.call(1).args).toEqual([
            "-cp", "/jars/videoprocessor.jar",
            "io.github.nadia5129.centroidfinder.SpeedDirectionApp",
            `/results-folder/${jobId}-raw.csv`,
            `/results-folder/${jobId}.csv`,
        ]);

        // Assert: the job is done, with the final CSV's URL
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("done");
        expect(job?.result).toBe(`/results/${jobId}.csv`);
    });

    it("deletes the raw CSV after the speed step succeeds", async () => {
        // Arrange: a real temporary results folder, so there is a real raw CSV to delete
        const resultsDir = await mkdtemp(path.join(tmpdir(), "results-"));
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startJob(store, { ...settings, resultsDir }, "intro.mp4", "ff0000", 120, fake.run);
        const rawCsv = path.join(resultsDir, `${jobId}-raw.csv`);
        await writeFile(rawCsv, "0.000,1,1\n");

        // Act: both steps work
        fake.call(0).onExit(0);
        fake.call(1).onExit(0);
        await waitUntilDeleted(rawCsv);

        // Assert
        expect(existsSync(rawCsv)).toBe(false);
    });

    it("keeps the raw CSV when the speed step fails", async () => {
        // Arrange: a real temporary results folder with a raw CSV in it
        const resultsDir = await mkdtemp(path.join(tmpdir(), "results-"));
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startJob(store, { ...settings, resultsDir }, "intro.mp4", "ff0000", 120, fake.run);
        const rawCsv = path.join(resultsDir, `${jobId}-raw.csv`);
        await writeFile(rawCsv, "0.000,1,1\n");

        // Act: the JAR works, but the speed step fails
        fake.call(0).onExit(0);
        fake.call(1).onExit(1);
        await waitForSave();

        // Assert: the raw CSV is still there, to help find the problem
        expect(existsSync(rawCsv)).toBe(true);
    });

    it("doesn't run the speed step when the JAR fails, and marks the job as an error", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fake.run);

        // Act: the JAR exits with 1
        fake.call(0).onExit(1);
        await waitForSave();

        // Assert: nothing else was started, and the job is an error
        expect(fake.calls.length).toBe(1);
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error processing video: the JAR exited with code 1");
    });

    it("marks the job as an error when the speed step fails", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fake.run);

        // Act: the JAR works, but the speed step exits with 1
        fake.call(0).onExit(0);
        fake.call(1).onExit(1);
        await waitForSave();

        // Assert
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error adding speed and direction: the JAR exited with code 1");
    });

    it("starting two jobs gives two different jobIds", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fakeRun = () => {};

        // Act
        const firstJobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fakeRun);
        const secondJobId = await startJob(store, settings, "intro.mp4", "ff0000", 120, fakeRun);

        // Assert
        expect(firstJobId).not.toBe(secondJobId);
    });
});

describe("startTwoColorJob", () => {
    // the folders and JAR path the real server would get from .env
    const settings = {
        jarPath: "/jars/videoprocessor.jar",
        videosDir: "/videos",
        resultsDir: "/results-folder",
    };

    it("saves the job with the first color and starts the JAR for the first color only", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();

        // Act
        const jobId = await startTwoColorJob(store, settings, "balls.mp4", "0f4f31", "651903", 30, fake.run);

        // Assert: the job is processing, with the first color saved
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("processing");
        expect(job?.targetColor).toBe("0f4f31");

        // Assert: only step 1 started (the others wait for it)
        expect(fake.calls.length).toBe(1);
        expect(fake.call(0).args).toEqual([
            "-jar", "/jars/videoprocessor.jar",
            "/videos/balls.mp4",
            `/results-folder/${jobId}-1.csv`,
            "0f4f31", "30",
        ]);
    });

    it("runs both colors, then the merge, then marks the job done", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startTwoColorJob(store, settings, "balls.mp4", "0f4f31", "651903", 30, fake.run);

        // Act: all three steps work
        fake.call(0).onExit(0);
        fake.call(1).onExit(0);
        fake.call(2).onExit(0);
        await waitForSave();

        // Assert: step 2 looked for the second color
        expect(fake.call(1).args).toEqual([
            "-jar", "/jars/videoprocessor.jar",
            "/videos/balls.mp4",
            `/results-folder/${jobId}-2.csv`,
            "651903", "30",
        ]);
        // Assert: step 3 merged the two CSVs into the final CSV
        expect(fake.call(2).args).toEqual([
            "-cp", "/jars/videoprocessor.jar",
            "io.github.nadia5129.centroidfinder.MultiObjectApp",
            `/results-folder/${jobId}.csv`,
            `/results-folder/${jobId}-1.csv`,
            `/results-folder/${jobId}-2.csv`,
        ]);
        // Assert: the job is done, with the final CSV's URL
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("done");
        expect(job?.result).toBe(`/results/${jobId}.csv`);
    });

    it("skips the other steps when the first color fails", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startTwoColorJob(store, settings, "balls.mp4", "0f4f31", "651903", 30, fake.run);

        // Act: step 1 exits with 1
        fake.call(0).onExit(1);
        await waitForSave();

        // Assert
        expect(fake.calls.length).toBe(1);
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error finding the first color: the JAR exited with code 1");
    });

    it("skips the merge when the second color fails", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startTwoColorJob(store, settings, "balls.mp4", "0f4f31", "651903", 30, fake.run);

        // Act: step 1 works, step 2 exits with 1
        fake.call(0).onExit(0);
        fake.call(1).onExit(1);
        await waitForSave();

        // Assert
        expect(fake.calls.length).toBe(2);
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error finding the second color: the JAR exited with code 1");
    });

    it("marks the job as an error that names the merge when the merge fails", async () => {
        // Arrange
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startTwoColorJob(store, settings, "balls.mp4", "0f4f31", "651903", 30, fake.run);

        // Act: both colors work, the merge exits with 1
        fake.call(0).onExit(0);
        fake.call(1).onExit(0);
        fake.call(2).onExit(1);
        await waitForSave();

        // Assert
        const job = await store.findJob(jobId);
        expect(job?.status).toBe("error");
        expect(job?.error).toBe("Error merging the two colors: the JAR exited with code 1");
    });

    it("deletes the two middle CSVs after the merge succeeds", async () => {
        // Arrange: a real temporary results folder with the two middle CSVs in it
        const resultsDir = await mkdtemp(path.join(tmpdir(), "results-"));
        const store = new FakeJobStore();
        const fake = makeFakeRun();
        const jobId = await startTwoColorJob(store, { ...settings, resultsDir }, "balls.mp4", "0f4f31", "651903", 30, fake.run);
        const firstCsv = path.join(resultsDir, `${jobId}-1.csv`);
        const secondCsv = path.join(resultsDir, `${jobId}-2.csv`);
        await writeFile(firstCsv, "0.000,1,1\n");
        await writeFile(secondCsv, "0.000,2,2\n");

        // Act: all three steps work
        fake.call(0).onExit(0);
        fake.call(1).onExit(0);
        fake.call(2).onExit(0);
        await waitUntilDeleted(firstCsv);
        await waitUntilDeleted(secondCsv);

        // Assert
        expect(existsSync(firstCsv)).toBe(false);
        expect(existsSync(secondCsv)).toBe(false);
    });
});
