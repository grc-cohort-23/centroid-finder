import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for how {@link TrackingApp} reports a detector that cannot start. OpenCV's native libraries
 * load on first use, and on a machine where they cannot (a missing system library, a Windows loader
 * problem) the JVM used to die with a bare uncaught error: exit code 1, which means "usage", and a
 * stack trace the server hides from the user. It must be exit code 7 with one readable line.
 */
public class TrackingAppNativeFailureTest {

    private static String[] flags(Path dir) {
        return new String[] {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("out.tracks.csv").toString(),
            "--summary", dir.resolve("out.summary.json").toString(),
            "--mode", "motion"};
    }

    /** Runs the app and returns its exit code, with what it wrote to stderr in {@code stderr[0]}. */
    private static int runCapturingStderr(String[] args, java.util.function.Function<ArgumentParser.TrackingArguments, TrackingApp.Setup> setup, String[] stderr) {
        PrintStream original = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setErr(new PrintStream(captured, true));
        try {
            return TrackingApp.run(args, setup);
        } finally {
            System.setErr(original);
            stderr[0] = captured.toString();
        }
    }

    // A native library that will not load while the detector is built: exit code 7 and a readable line
    @Test
    void nativeLibraryFailsWhenBuildingTheDetector_isExitCode7(@TempDir Path dir) {
        String[] stderr = new String[1];

        int exit = runCapturingStderr(flags(dir), arguments -> {
            throw new UnsatisfiedLinkError("no jniopencv_core in java.library.path");
        }, stderr);

        assertEquals(TrackingApp.EXIT_MODEL_FAILED, exit);
        assertTrue(stderr[0].contains("Error loading native libraries (OpenCV)"), stderr[0]);
        assertTrue(stderr[0].contains("no jniopencv_core in java.library.path"), stderr[0]);
        assertFalse(Files.exists(dir.resolve("out.tracks.csv")));
    }

    // OpenCV's classes load on first use, so the failure can also come out of the frame loop
    @Test
    void nativeLibraryFailsOnFirstFrame_isExitCode7(@TempDir Path dir) {
        String[] stderr = new String[1];
        Detector failing = new Detector() {
            @Override
            public List<Detection> detect(BufferedImage frame) {
                throw new NoClassDefFoundError("Could not initialize class org.bytedeco.opencv.global.opencv_video");
            }
        };

        int exit = runCapturingStderr(flags(dir), arguments -> new TrackingApp.Setup(failing, "{}"), stderr);

        assertEquals(TrackingApp.EXIT_MODEL_FAILED, exit);
        assertTrue(stderr[0].contains("Error loading native libraries (OpenCV)"), stderr[0]);
        assertFalse(Files.exists(dir.resolve("out.tracks.csv")));
    }

    // The message names the root cause, not the wrapper, so it says what actually could not load
    @Test
    void nativeLibraryMessage_namesTheRootCause() {
        LinkageError wrapped = new NoClassDefFoundError("Could not initialize class X");
        wrapped.initCause(new UnsatisfiedLinkError("libgtk-x11-2.0.so.0: cannot open shared object file"));

        String message = TrackingApp.nativeLibraryMessage(wrapped);

        assertEquals("Error loading native libraries (OpenCV): UnsatisfiedLinkError: libgtk-x11-2.0.so.0: cannot open shared object file", message);
    }

    // A model file that is missing is still exit code 7 (unchanged)
    @Test
    void modelLoadException_isStillExitCode7(@TempDir Path dir) {
        String[] stderr = new String[1];

        int exit = runCapturingStderr(flags(dir), arguments -> {
            throw new ModelLoadException("model not found", null);
        }, stderr);

        assertEquals(TrackingApp.EXIT_MODEL_FAILED, exit);
        assertTrue(stderr[0].contains("Error loading model: model not found"), stderr[0]);
    }
}
