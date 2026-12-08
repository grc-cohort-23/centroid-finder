import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.function.Function;

/**
 * The tracking application: every mode, named flags, and the tracks CSV plus summary JSON
 * described in docs/planning/tracksFormat.md.
 *
 * Usage:
 *   java -cp videoprocessor.jar TrackingApp --input in.mp4 --output out.tracks.csv
 *       --summary out.summary.json --mode color --color FF0000 --threshold 100 [--fps 10]
 *       [--annotated out.annotated.mp4]
 *   (modes: color needs --color and --threshold, click needs --box x,y,w,h, motion and faces need nothing,
 *   objects takes optional --classes person,car and --confidence 0.4, animals takes only --confidence,
 *   cars takes --confidence and an optional --line x1,y1,x2,y2 that counts what crosses it;
 *   --annotated also writes a video of the sampled frames with a box and id on every track, see
 *   {@link AnnotatedVideoWriter}, and names it in the summary)
 *
 * It sits next to {@link VideoSummaryApp}, which keeps its four positional arguments and its
 * {@code timestamp,x,y} CSV because the server and the tests depend on them. Both apps run the
 * same Detector and Tracker over sampled frames; they differ in how they are called and what
 * they write.
 *
 * Exit codes are the ones in {@link VideoSummaryApp} (0 ok, 1 usage, 2 bad threshold, 3 bad
 * color, 4 video won't open, 5 decode failed, 6 output write failed) plus
 * {@value #EXIT_MODEL_FAILED}: a model file is missing, or a model or native library (OpenCV) failed to
 * load. Errors go to stderr.
 */
public class TrackingApp {
    /** Exit code: a model file is missing, or a model or native library could not be loaded. */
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
        return run(args, arguments -> createSetup(arguments, faceModelPath));
    }

    /** The detector for a run and the parameters it ran with, as the summary JSON reports them. */
    record Setup(Detector detector, String paramsJson) {}

    /**
     * Runs the pipeline with a given way of building the detector. Tests use this to check how a
     * detector that cannot start is reported.
     *
     * @param args the command-line flags described in the class documentation
     * @param setupFactory builds the detector and parameters for the checked arguments
     * @return {@link VideoSummaryApp#EXIT_OK} on success, otherwise a non-zero exit code
     */
    static int run(String[] args, Function<ArgumentParser.TrackingArguments, Setup> setupFactory) {
        ArgumentParser.TrackingArguments arguments;
        try {
            arguments = ArgumentParser.parseTrackingArguments(args);
        } catch (ArgumentParser.ArgumentException e) {
            System.err.println(e.getMessage());
            return exitCodeFor(e.getProblem());
        }

        // Build the detector and params JSON for the requested mode. Loading a model or OpenCV's
        // native libraries can fail here, and that is reported as exit code 7, not a bare crash.
        Detector detector;
        String paramsJson;
        try {
            Setup setup = setupFactory.apply(arguments);
            detector = setup.detector();
            paramsJson = setup.paramsJson();
        } catch (ModelLoadException e) {
            System.err.println("Error loading model: " + e.getMessage());
            return EXIT_MODEL_FAILED;
        } catch (LinkageError e) {
            System.err.println(nativeLibraryMessage(e));
            return EXIT_MODEL_FAILED;
        }
        // A tracker remembers earlier frames, so each run gets a new one. Motion can find several
        // moving things, so it needs ids per object; the other modes follow a single target.
        // Objects mode uses ByteTrack: its second pass keeps a track alive through low-score frames.
        boolean manyObjects = ArgumentParser.MODE_MOTION.equals(arguments.mode())
                || ArgumentParser.MODE_FACES.equals(arguments.mode());
        Tracker tracker = ArgumentParser.usesObjectDetector(arguments.mode())
                ? new ByteTrackTracker()
                : manyObjects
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

        // The annotated video is written while the frames are processed, so it is closed with the grabber.
        // A null resource is skipped by try-with-resources, so no flag means no writer and no file.
        AnnotatedVideoWriter annotated = arguments.annotatedVideoPath() == null
                ? null
                : new AnnotatedVideoWriter(arguments.annotatedVideoPath(), arguments.fps());
        // The cars mode can count what crosses a line; the counter sees each frame before the video does,
        // so the totals drawn on a frame include that frame.
        LineCounter counter = arguments.line() == null ? null : new LineCounter(arguments.line());
        if (annotated != null) {
            annotated.showLine(counter);
        }
        FrameListener listener = annotated == null ? counter
                : counter == null ? annotated
                : (image, frame) -> {
                    counter.onFrame(image, frame);
                    annotated.onFrame(image, frame);
                };
        TrackingResult result;
        try (grabber; annotated) {
            result = new SamplingVideoGroupFinder(grabber, detector, tracker, 1.0 / arguments.fps()).trackFrames(listener);
        } catch (OutputWriteException e) {
            closeDetector(detector);
            System.err.println("Error writing output: " + e.getMessage()
                    + (e.getCause() != null ? " (" + e.getCause().getMessage() + ")" : ""));
            return VideoSummaryApp.EXIT_CSV_WRITE_FAILED;
        } catch (ModelLoadException e) {
            closeDetector(detector);
            System.err.println("Error loading model: " + e.getMessage());
            return EXIT_MODEL_FAILED;
        } catch (LinkageError e) {
            // OpenCV's natives load on first use, which is inside the frame loop.
            closeDetector(detector);
            System.err.println(nativeLibraryMessage(e));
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
            String annotatedName = annotated != null && annotated.hasOutput() ? annotated.fileName() : null;
            new SummaryJsonWriter(arguments.summaryJsonPath()).write(arguments.mode(), paramsJson, arguments.fps(), result,
                    annotatedName, counter == null ? null : counter.result());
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

    /**
     * Builds the stderr line for a native library that would not load, with the cause. The
     * original error is a stack trace that the server logs but does not show the user, so the
     * one line has to say what failed.
     *
     * @param error the UnsatisfiedLinkError or NoClassDefFoundError that was thrown
     * @return one line naming the problem and the underlying reason
     */
    static String nativeLibraryMessage(LinkageError error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return "Error loading native libraries (OpenCV): " + root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    /**
     * Builds the detector for the checked arguments.
     *
     * @param arguments the checked command-line flags
     * @param faceModelPath where the YuNet model file is expected (only used by the faces mode)
     * @return the detector and the parameters to put in the summary
     * @throws ModelLoadException if a model file is missing or cannot be loaded
     */
    static Setup createSetup(ArgumentParser.TrackingArguments arguments, Path faceModelPath) {
        if (ArgumentParser.MODE_MOTION.equals(arguments.mode())) {
            return new Setup(new MotionDetector(), "{}");
        }
        if (ArgumentParser.MODE_FACES.equals(arguments.mode())) {
            return new Setup(new YuNetFaceDetector(faceModelPath), "{}");
        }
        if (ArgumentParser.usesObjectDetector(arguments.mode())) {
            java.util.Set<Integer> classIds = arguments.classIds();
            String classes = classIds == null ? "null"
                    : classIds.stream().map(id -> "\"" + CocoClasses.nameOf(id) + "\"")
                            .collect(java.util.stream.Collectors.joining(", ", "[", "]"));
            String line = !ArgumentParser.MODE_CARS.equals(arguments.mode()) ? ""
                    : ", \"line\": " + (arguments.line() == null ? "null" : "\"" + arguments.line().asText() + "\"");
            return new Setup(new OnnxObjectDetector(OnnxObjectDetector.defaultModelPath(), classIds,
                    (float) arguments.confidence()),
                    "{ \"classes\": " + classes + ", \"confidence\": " + arguments.confidence() + line + " }");
        }
        if (ArgumentParser.MODE_CLICK.equals(arguments.mode())) {
            Box box = arguments.box();
            return new Setup(new ClickDetector(box),
                    String.format("{ \"box\": \"%d,%d,%d,%d\" }", box.x(), box.y(), box.width(), box.height()));
        }
        ColorDistanceFinder distanceFinder = new EuclideanColorDistance();
        ImageBinarizer binarizer = new DistanceImageBinarizer(distanceFinder, arguments.targetColor(), arguments.threshold());
        ImageGroupFinder imageGroupFinder = new BinarizingImageGroupFinder(binarizer, new DfsBinaryGroupFinder());
        return new Setup(new ColorDetector(imageGroupFinder),
                String.format("{ \"color\": \"%06X\", \"threshold\": %d }", arguments.targetColor(), arguments.threshold()));
    }

    private static void closeDetector(Detector detector) {
        if (detector instanceof AutoCloseable ac) {
            try { ac.close(); } catch (Exception ignored) {}
        }
    }
}
