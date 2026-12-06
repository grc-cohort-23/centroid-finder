import { spawn } from "node:child_process";
import type { JobStatus } from "./jobStore.js";


// Builds the arguments for: java -jar <jarPath> <inputPath> <outputCsv> <targetColor> <threshold>
// "java" itself is the command, so it's not in this list.
export function buildJarArgs(
    jarPath: string, 
    inputPath: string, 
    outputCsv: string, 
    targetColor: string, 
    threshold: string
): string[] {

    return ["-jar", jarPath, inputPath, outputCsv, targetColor, threshold];
}

// The Java class (inside the JAR) that adds speed and direction to a seconds,x,y CSV
export const SPEED_APP_CLASS = "io.github.nadia5129.centroidfinder.SpeedDirectionApp";

// Builds the arguments for: java -cp <jarPath> <SPEED_APP_CLASS> <inputCsv> <outputCsv>
// -cp (instead of -jar) lets us pick a class that isn't the JAR's main class.
export function buildSpeedArgs(jarPath: string, inputCsv: string, outputCsv: string): string[] {
    return ["-cp", jarPath, SPEED_APP_CLASS, inputCsv, outputCsv];
}

// The Java class (inside the JAR) that merges one seconds,x,y CSV per color into one seconds,id,x,y CSV
export const MERGE_APP_CLASS = "io.github.nadia5129.centroidfinder.MultiObjectApp";

// Builds the arguments for: java -cp <jarPath> <MERGE_APP_CLASS> <outputCsv> <inputCsv1> <inputCsv2> ...
// The first input becomes object 1, the second becomes object 2, and so on.
export function buildMergeArgs(jarPath: string, outputCsv: string, inputCsvs: string[]): string[] {
    return ["-cp", jarPath, MERGE_APP_CLASS, outputCsv, ...inputCsvs];
}

// Starts a program in the background, so the server doesn't wait for it to finish.
// When the program is done, onExit gets its exit code (0 = success, anything else = failed).
// If the program can't start at all (like java isn't installed), onExit gets null.
export function runInBackground(
    command: string,
    args: string[],
    onExit: (code: number | null) => void
): void {
    const child = spawn(command, args, {
        detached: true,  // runs on its own, not tied to the server
        stdio: "ignore", // we don't read its output (the CSV is our result)
    });

    // the program ran and finished
    child.on("exit", (code) => onExit(code));

    // the program couldn't start. We must listen for this, or the whole server crashes
    child.on("error", () => onExit(null));

    // lets the server stop without waiting for this program
    child.unref();
}

// Turns the JAR's exit code into the job's status.
// 0 means the JAR finished without problems. Anything else, or null (it couldn't start), is an error.
export function statusFromExitCode(code: number | null): JobStatus {
    if (code === 0) {
        return "done";
    }
    return "error";
}
