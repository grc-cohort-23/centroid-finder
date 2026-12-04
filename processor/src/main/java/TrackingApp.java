import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * The tracking application: every mode, named flags, and the tracks CSV plus summary JSON
 * described in docs/planning/tracksFormat.md.
 *
 * Usage:
 *   java -cp videoprocessor.jar TrackingApp --input in.mp4 --output out.tracks.csv
 *       --summary out.summary.json --mode color --color FF0000 --threshold 100 [--fps 10]
 *   (modes: color needs --color and --threshold, click needs --box x,y,w,h, motion and faces need nothing)
 *
 * It sits next to {@link VideoSummaryApp}, which keeps its four positional arguments and its
 * {@code timestamp,x,y} CSV because the server and the tests depend on them. Both apps run the
 * same Detector and Tracker over sampled frames; they differ in how they are called and what
 * they write.
 *
 * Exit codes are the ones in {@link VideoSummaryApp} (0 ok, 1 usage, 2 bad threshold, 3 bad
 * color, 4 video won't open, 5 decode failed, 6 output write failed) plus
 * {@value #EXIT_MODEL_FAILED}: a model file is missing or failed to load. Errors go to stderr.
 */
public class TrackingApp {
    /** Exit code: a model file is missing or could not be loaded. */
    static final int EXIT_MODEL_FAILED = 7;

    /**
     * Entry point. Runs the app and exits the JVM with a non-zero code if anything failed.
     *
     * @param args the command-line flags described in the class documentation
     */
    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != VideoSummaryApp.EXIT_OK) {
            System.exit(exitCode);
        }
    }

    /**
     * Runs the whole tracking pipeline and reports how it went as an exit code. Nothing in here
     * calls System.exit, so tests can call it directly.
     *
     * @param args the command-line flags described in the class documentation
     * @return {@link VideoSummaryApp#EXIT_OK} on success, otherwise a non-zero exit code
     */
    static int run(String[] args) {
        return run(args, YuNetFaceDetector.defaultModelPath());
    }

    /**
     * Runs the pipeline with the face model at a given path. Tests use this to check a missing
     * model without touching the environment.
     *
     * @param args the command-line flags described in the class documentation
     * @param faceModelPath where the YuNet model file is expected (only used by the faces mode)
     * @return {@link VideoSummaryApp#EXIT_OK} on success, otherwise a non-zero exit code
     */
    static int run(String[] args, Path faceModelPath) {
        ArgumentParser.TrackingArguments arguments;
        try {
            arguments = ArgumentParser.parseTrackingArguments(args);
        } catch (ArgumentParser.ArgumentException e) {
            System.err.println(e.getMessage());
            return exitCodeFor(e.getProblem());
        }

        // Build the detector and params JSON for the requested mode.
        Detector detector;
        String paramsJson;
        if (ArgumentParser.MODE_MOTION.equals(arguments.mode())) {
            detector = new MotionDetector();
            paramsJson = "{}";
        } else if (ArgumentParser.MODE_FACES.equals(arguments.mode())) {
            try {
                detector = new YuNetFaceDetector(faceModelPath);
            } catch (ModelLoadException e) {
                System.err.println("Error loading model: " + e.getMessage());
                return EXIT_MODEL_FAILED;
            }
            paramsJson = "{}";
        } else if (ArgumentParser.MODE_CLICK.equals(arguments.mode())) {
            Box box = arguments.box();
            detector = new ClickDetector(box);
            paramsJson = String.format("{ \"box\": \"%d,%d,%d,%d\" }",
                    box.x(), box.y(), box.width(), box.height());
        } else {
            ColorDistanceFinder distanceFinder = new EuclideanColorDistance();
            ImageBinarizer binarizer = new DistanceImageBinarizer(distanceFinder, arguments.targetColor(), arguments.threshold());
            ImageGroupFinder imageGroupFinder = new BinarizingImageGroupFinder(binarizer, new DfsBinaryGroupFinder());
            detector = new ColorDetector(imageGroupFinder);
            paramsJson = String.format("{ \"color\": \"%06X\", \"threshold\": %d }", arguments.targetColor(), arguments.threshold());
        }
        // A tracker remembers earlier frames, so each run gets a new one. Motion can find several
        // moving things, so it needs ids per object; the other modes follow a single target.
        boolean manyObjects = ArgumentParser.MODE_MOTION.equals(arguments.mode())
                || ArgumentParser.MODE_FACES.equals(arguments.mode());
        Tracker tracker = manyObjects
                ? new IouTracker()
                : new SingleTargetTracker();

        FfmpegVideoFrameGrabber grabber;
        try {
            grabber = new FfmpegVideoFrameGrabber(arguments.inputVideoPath());
        } catch (IOException e) {
            closeDetector(detector);
            System.err.println("Error opening video: " + arguments.inputVideoPath() + " (" + e.getMessage() + ")");
            return VideoSummaryApp.EXIT_VIDEO_OPEN_FAILED;
        }

        TrackingResult result;
        try (grabber) {
            result = new SamplingVideoGroupFinder(grabber, detector, tracker, 1.0 / arguments.fps()).trackFrames();
        } catch (ModelLoadException e) {
            closeDetector(detector);
            System.err.println("Error loading model: " + e.getMessage());
            return EXIT_MODEL_FAILED;
        } catch (UncheckedIOException e) {
            closeDetector(detector);
            System.err.println("Error reading video: " + arguments.inputVideoPath() + " (" + e.getCause().getMessage() + ")");
            return VideoSummaryApp.EXIT_VIDEO_READ_FAILED;
        } catch (IOException e) {
            closeDetector(detector);
            System.err.println("Error closing video: " + arguments.inputVideoPath() + " (" + e.getMessage() + ")");
            return VideoSummaryApp.EXIT_VIDEO_READ_FAILED;
        }
        closeDetector(detector);
        try {
            new TracksCsvWriter(arguments.tracksCsvPath()).write(result);
            new SummaryJsonWriter(arguments.summaryJsonPath()).write(arguments.mode(), paramsJson, arguments.fps(), result);
        } catch (FileNotFoundException e) {
            System.err.println("Error writing output: " + e.getMessage());
            return VideoSummaryApp.EXIT_CSV_WRITE_FAILED;
        }

        System.out.println("Tracks saved as " + arguments.tracksCsvPath());
        return VideoSummaryApp.EXIT_OK;
    }

    /**
     * Maps a kind of argument mistake to an exit code.
     *
     * @param problem what {@link ArgumentParser} found wrong
     * @return the matching exit code
     */
    private static int exitCodeFor(ArgumentParser.Problem problem) {
        return switch (problem) {
            case WRONG_ARGUMENT_COUNT, BAD_USAGE, BAD_FPS, BAD_BOX -> VideoSummaryApp.EXIT_USAGE;
            case BAD_THRESHOLD -> VideoSummaryApp.EXIT_BAD_THRESHOLD;
            case BAD_COLOR -> VideoSummaryApp.EXIT_BAD_COLOR;
        };
    }

    private static void closeDetector(Detector detector) {
        if (detector instanceof AutoCloseable ac) {
            try { ac.close(); } catch (Exception ignored) {}
        }
    }
}
