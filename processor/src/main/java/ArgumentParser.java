import java.util.regex.Pattern;

/**
 * Reads and checks the command-line arguments of the processor, so {@link VideoSummaryApp} and
 * {@link ImageSummaryApp} do not each carry their own copy of the parsing.
 *
 * <p>Where it fits: the Express server starts the processor as
 * {@code java -jar videoprocessor.jar <input_video> <output_csv> <hex_target_color> <threshold>}
 * (see server/lib/jobRunner.js). That argument order is a contract with the server and does not
 * change. This class only decides whether the arguments are valid and what is wrong with them;
 * {@link VideoSummaryApp} turns a problem into an exit code and a message on stderr.
 *
 * <p>It checks the shape of the values only. It never touches the file system, so a missing
 * video or an unwritable output folder is found later, when those files are opened.
 */
public final class ArgumentParser {

    /** What was wrong with the arguments. {@link VideoSummaryApp} maps each one to an exit code. */
    public enum Problem {
        /** The wrong number of arguments was given. */
        WRONG_ARGUMENT_COUNT,
        /** The threshold is not an integer. */
        BAD_THRESHOLD,
        /** The target color is not exactly six hex digits (RRGGBB). */
        BAD_COLOR,
        /** A named flag is unknown, repeated, missing its value or missing, or the mode is unknown. */
        BAD_USAGE,
        /** The --fps value is not a number greater than zero. */
        BAD_FPS,
        /** The --box value is not a valid x,y,w,h bounding box. */
        BAD_BOX
    }

    /**
     * Thrown when the arguments are not valid. The message is the line to show the user, and
     * {@link #getProblem()} says which kind of mistake it was.
     */
    public static class ArgumentException extends Exception {
        private final Problem problem;

        /**
         * @param problem which kind of mistake was found
         * @param message the line to print to stderr
         */
        public ArgumentException(Problem problem, String message) {
            super(message);
            this.problem = problem;
        }

        /** @return which kind of mistake was found */
        public Problem getProblem() {
            return problem;
        }
    }

    /**
     * The four arguments of the video processor, already checked.
     *
     * @param inputVideoPath the path of the video to read (not checked to exist here)
     * @param outputCsvPath  the path of the CSV to write (not checked to be writable here)
     * @param targetColor    the target color as a 24-bit integer 0xRRGGBB
     * @param threshold      the color-distance threshold used for binarizing
     */
    public record VideoArguments(String inputVideoPath, String outputCsvPath, int targetColor, int threshold) {}

    /**
     * The named flags of {@link TrackingApp}, already checked.
     *
     * @param mode the tracking mode id ("color", "click", "motion", "faces" or "objects")
     * @param inputVideoPath the path of the video to read (not checked to exist here)
     * @param tracksCsvPath the path of the tracks CSV to write
     * @param summaryJsonPath the path of the summary JSON to write
     * @param targetColor the color mode's target color as 0xRRGGBB (0 when the mode has none)
     * @param threshold the color mode's threshold (0 when the mode has none)
     * @param fps how many frames per second to sample
     * @param box the click mode's initial bounding box (null when the mode has none)
     * @param annotatedVideoPath where to write the annotated video (boxes and ids drawn on the
     *        sampled frames), or null when --annotated was not given
     * @param classIds the objects mode's COCO category ids to keep, or null for every class (null in
     *        every other mode)
     * @param confidence the objects mode's lowest probability to keep, 0 to 1 (the default in every
     *        other mode, where it is not used)
     * @param line the cars mode's counting line, or null when --line was not given (null in every other mode)
     */
    public record TrackingArguments(String mode, String inputVideoPath, String tracksCsvPath,
            String summaryJsonPath, int targetColor, int threshold, double fps, Box box,
            String annotatedVideoPath, java.util.Set<Integer> classIds, double confidence, Line line) {

        /** The arguments of a run without a counting line (every mode except cars). */
        public TrackingArguments(String mode, String inputVideoPath, String tracksCsvPath,
                String summaryJsonPath, int targetColor, int threshold, double fps, Box box,
                String annotatedVideoPath, java.util.Set<Integer> classIds, double confidence) {
            this(mode, inputVideoPath, tracksCsvPath, summaryJsonPath, targetColor, threshold, fps, box,
                    annotatedVideoPath, classIds, confidence, null);
        }

        /** The arguments of a run with no objects settings (every mode except objects). */
        public TrackingArguments(String mode, String inputVideoPath, String tracksCsvPath,
                String summaryJsonPath, int targetColor, int threshold, double fps, Box box,
                String annotatedVideoPath) {
            this(mode, inputVideoPath, tracksCsvPath, summaryJsonPath, targetColor, threshold, fps, box,
                    annotatedVideoPath, null, DEFAULT_OBJECT_CONFIDENCE);
        }

        /** The arguments of a run that does not write an annotated video. */
        public TrackingArguments(String mode, String inputVideoPath, String tracksCsvPath,
                String summaryJsonPath, int targetColor, int threshold, double fps, Box box) {
            this(mode, inputVideoPath, tracksCsvPath, summaryJsonPath, targetColor, threshold, fps, box, null);
        }
    }

    /** The usage line printed when {@link TrackingApp}'s flags are wrong. */
    static final String TRACKING_USAGE =
            "Usage: java -cp videoprocessor.jar TrackingApp --input <video> --output <tracks.csv> "
            + "--summary <summary.json> [--mode color|click|motion|faces|objects|animals|cars] "
            + "[--color RRGGBB --threshold N | --box x,y,w,h | --classes person,car --confidence 0.4 | "
            + "--confidence 0.4 [--line x1,y1,x2,y2]] "
            + "[--fps N] [--annotated <video.mp4>]";

    /** The sampling rate when --fps is not given (detection modes want about 10 frames per second). */
    static final double DEFAULT_FPS = 10.0;

    /** Color tracking mode: finds the largest group of pixels matching a chosen color. */
    static final String MODE_COLOR = "color";

    /** Click-to-track mode: tracks the object inside the initial bounding box using CSRT. */
    static final String MODE_CLICK = "click";

    /** Motion mode: reports everything that moves against a still background; needs no settings. */
    static final String MODE_MOTION = "motion";

    /** Faces mode: finds faces with the YuNet model; needs no settings (only detection, never identity). */
    static final String MODE_FACES = "faces";

    /** Objects mode: finds everyday objects (the 80 COCO classes) with RF-DETR, optionally only some classes. */
    static final String MODE_OBJECTS = "objects";

    /**
     * Animals mode: the objects mode with a fixed list of classes (the ten COCO animals, see
     * {@link CocoClasses#ANIMALS}). It takes --confidence but not --classes.
     */
    static final String MODE_ANIMALS = "animals";

    /**
     * Cars mode: the objects mode with a fixed list of vehicle classes (bicycle, car, motorcycle, bus, truck,
     * see {@link CocoClasses#VEHICLES}). It takes --confidence and an optional --line, and counts the tracks
     * that cross the line in each direction.
     */
    static final String MODE_CARS = "cars";

    /** The objects mode's lowest probability when --confidence is not given. */
    static final double DEFAULT_OBJECT_CONFIDENCE = 0.4;

    /** The message for a --line that is not four whole numbers for two different points. */
    static final String BAD_LINE_MESSAGE = "--line must be four whole numbers x1,y1,x2,y2 for two different points.";

    /**
     * The class list a mode has built in, if it has one.
     *
     * @param mode a tracking mode id
     * @return the animal classes for animals, the vehicle classes for cars, and null for every other mode
     *         (objects takes its list from --classes)
     */
    static java.util.Set<Integer> fixedClasses(String mode) {
        if (MODE_ANIMALS.equals(mode)) {
            return CocoClasses.ANIMALS;
        }
        return MODE_CARS.equals(mode) ? CocoClasses.VEHICLES : null;
    }

    /**
     * Says whether a mode runs the RF-DETR object detector (and so uses ByteTrack and takes --confidence).
     *
     * @param mode a tracking mode id
     * @return true for the objects, animals and cars modes
     */
    static boolean usesObjectDetector(String mode) {
        return MODE_OBJECTS.equals(mode) || MODE_ANIMALS.equals(mode) || MODE_CARS.equals(mode);
    }

    /** The message for a --confidence value outside 0 to 1. */
    static final String BAD_CONFIDENCE_MESSAGE = "--confidence must be a number greater than 0 and at most 1.";

    /** The usage line printed when the wrong number of arguments is given. */
    static final String VIDEO_USAGE =
            "Usage: java -jar videoprocessor.jar <input_video> <output_csv> <hex_target_color> <threshold>";

    /** The message for a threshold that is not an integer. */
    static final String BAD_THRESHOLD_MESSAGE = "Threshold must be an integer.";

    /** The message for a color that is not RRGGBB. */
    static final String BAD_COLOR_MESSAGE = "Invalid hex target color. Please provide a color in RRGGBB format.";

    /** Exactly six hex digits, matching the documented RRGGBB format. */
    private static final Pattern HEX_COLOR = Pattern.compile("[0-9A-Fa-f]{6}");

    private ArgumentParser() {
        // only static methods
    }

    /**
     * Checks the four command-line arguments of the video processor, in this order:
     * the argument count, then the threshold, then the color. If both the threshold and the color
     * are wrong, the threshold is the one reported.
     *
     * @param args the command-line arguments: input video, output CSV, hex color, threshold
     * @return the checked arguments
     * @throws ArgumentException if the count is wrong, the threshold is not an integer, or the
     *         color is not exactly six hex digits
     */
    public static VideoArguments parseVideoArguments(String[] args) throws ArgumentException {
        if (args.length != 4) {
            throw new ArgumentException(Problem.WRONG_ARGUMENT_COUNT, VIDEO_USAGE);
        }

        int threshold;
        try {
            threshold = parseThreshold(args[3]);
        } catch (NumberFormatException e) {
            throw new ArgumentException(Problem.BAD_THRESHOLD, BAD_THRESHOLD_MESSAGE);
        }

        int targetColor;
        try {
            targetColor = parseTargetColor(args[2]);
        } catch (NumberFormatException e) {
            throw new ArgumentException(Problem.BAD_COLOR, BAD_COLOR_MESSAGE);
        }

        return new VideoArguments(args[0], args[1], targetColor, threshold);
    }

    /**
     * Checks the named flags of {@link TrackingApp}: {@code --input}, {@code --output} and
     * {@code --summary} are required; {@code --mode} defaults to color, {@code --fps} to 10, and
     * the color mode also needs {@code --color} and {@code --threshold}. Each flag is followed by
     * its value, and a flag given twice or one that does not exist is an error.
     *
     * @param args the command-line arguments
     * @return the checked arguments
     * @throws ArgumentException with {@link Problem#BAD_USAGE} for a missing, unknown or repeated
     *         flag or an unknown mode, {@link Problem#BAD_COLOR}, {@link Problem#BAD_THRESHOLD}
     *         or {@link Problem#BAD_FPS} for a bad value
     */
    public static TrackingArguments parseTrackingArguments(String[] args) throws ArgumentException {
        java.util.Map<String, String> flags = new java.util.HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            String flag = args[i];
            if (!java.util.Set.of("--mode", "--input", "--output", "--summary", "--color", "--threshold", "--fps", "--box", "--annotated", "--classes", "--confidence", "--line").contains(flag)) {
                throw new ArgumentException(Problem.BAD_USAGE, "Unknown argument: " + flag + "\n" + TRACKING_USAGE);
            }
            if (i + 1 >= args.length) {
                throw new ArgumentException(Problem.BAD_USAGE, "Missing value for " + flag + "\n" + TRACKING_USAGE);
            }
            if (flags.put(flag, args[i + 1]) != null) {
                throw new ArgumentException(Problem.BAD_USAGE, flag + " was given twice\n" + TRACKING_USAGE);
            }
        }

        for (String required : new String[] {"--input", "--output", "--summary"}) {
            if (!flags.containsKey(required)) {
                throw new ArgumentException(Problem.BAD_USAGE, "Missing " + required + "\n" + TRACKING_USAGE);
            }
        }

        String mode = flags.getOrDefault("--mode", MODE_COLOR);
        if (!mode.equals(MODE_COLOR) && !mode.equals(MODE_CLICK) && !mode.equals(MODE_MOTION) && !mode.equals(MODE_FACES)
                && !usesObjectDetector(mode)) {
            throw new ArgumentException(Problem.BAD_USAGE, "Unknown mode: " + mode + "\n" + TRACKING_USAGE);
        }
        if (!mode.equals(MODE_OBJECTS) && flags.containsKey("--classes")) {
            throw new ArgumentException(Problem.BAD_USAGE, fixedClasses(mode) != null
                    ? "The " + mode + " mode has a fixed list of classes; use --mode objects --classes ... for your own list\n" + TRACKING_USAGE
                    : "The " + mode + " mode does not use --classes\n" + TRACKING_USAGE);
        }
        if (!mode.equals(MODE_CARS) && flags.containsKey("--line")) {
            throw new ArgumentException(Problem.BAD_USAGE, "The " + mode + " mode does not use --line\n" + TRACKING_USAGE);
        }
        if (!usesObjectDetector(mode) && flags.containsKey("--confidence")) {
            throw new ArgumentException(Problem.BAD_USAGE, "The " + mode + " mode does not use --confidence\n" + TRACKING_USAGE);
        }

        double fps = DEFAULT_FPS;
        if (flags.containsKey("--fps")) {
            try {
                fps = Double.parseDouble(flags.get("--fps"));
            } catch (NumberFormatException e) {
                throw new ArgumentException(Problem.BAD_FPS, BAD_FPS_MESSAGE);
            }
            if (!(fps > 0) || Double.isInfinite(fps)) {
                throw new ArgumentException(Problem.BAD_FPS, BAD_FPS_MESSAGE);
            }
        }

        if (usesObjectDetector(mode)) {
            for (String other : new String[] {"--color", "--threshold", "--box"}) {
                if (flags.containsKey(other)) {
                    throw new ArgumentException(Problem.BAD_USAGE, "The " + mode + " mode does not use " + other + "\n" + TRACKING_USAGE);
                }
            }
            java.util.Set<Integer> classIds = fixedClasses(mode) != null ? fixedClasses(mode)
                    : flags.containsKey("--classes") ? parseClasses(flags.get("--classes")) : null;
            Line line = null;
            if (flags.containsKey("--line")) {
                try {
                    line = Line.parse(flags.get("--line"));
                } catch (IllegalArgumentException e) {
                    throw new ArgumentException(Problem.BAD_USAGE, BAD_LINE_MESSAGE);
                }
            }
            double confidence = DEFAULT_OBJECT_CONFIDENCE;
            if (flags.containsKey("--confidence")) {
                try {
                    confidence = Double.parseDouble(flags.get("--confidence"));
                } catch (NumberFormatException e) {
                    throw new ArgumentException(Problem.BAD_USAGE, BAD_CONFIDENCE_MESSAGE);
                }
                if (!(confidence > 0) || confidence > 1) {
                    throw new ArgumentException(Problem.BAD_USAGE, BAD_CONFIDENCE_MESSAGE);
                }
            }
            return new TrackingArguments(mode, flags.get("--input"), flags.get("--output"),
                    flags.get("--summary"), 0, 0, fps, null, flags.get("--annotated"), classIds, confidence, line);
        }

        if (mode.equals(MODE_MOTION) || mode.equals(MODE_FACES)) {
            // These modes have no settings, so a flag meant for another mode is a mistake, not ignored.
            for (String other : new String[] {"--color", "--threshold", "--box"}) {
                if (flags.containsKey(other)) {
                    throw new ArgumentException(Problem.BAD_USAGE, "The " + mode + " mode does not use " + other + "\n" + TRACKING_USAGE);
                }
            }
            return new TrackingArguments(mode, flags.get("--input"), flags.get("--output"),
                    flags.get("--summary"), 0, 0, fps, null, flags.get("--annotated"));
        }

        if (mode.equals(MODE_CLICK)) {
            if (!flags.containsKey("--box")) {
                throw new ArgumentException(Problem.BAD_USAGE, "The click mode needs --box\n" + TRACKING_USAGE);
            }
            Box box;
            try {
                box = parseBox(flags.get("--box"));
            } catch (NumberFormatException e) {
                throw new ArgumentException(Problem.BAD_BOX, BAD_BOX_MESSAGE);
            }
            return new TrackingArguments(mode, flags.get("--input"), flags.get("--output"),
                    flags.get("--summary"), 0, 0, fps, box, flags.get("--annotated"));
        }

        // color mode
        for (String required : new String[] {"--color", "--threshold"}) {
            if (!flags.containsKey(required)) {
                throw new ArgumentException(Problem.BAD_USAGE, "The color mode needs " + required + "\n" + TRACKING_USAGE);
            }
        }
        int threshold;
        try {
            threshold = parseThreshold(flags.get("--threshold"));
        } catch (NumberFormatException e) {
            throw new ArgumentException(Problem.BAD_THRESHOLD, BAD_THRESHOLD_MESSAGE);
        }
        int targetColor;
        try {
            targetColor = parseTargetColor(flags.get("--color"));
        } catch (NumberFormatException e) {
            throw new ArgumentException(Problem.BAD_COLOR, BAD_COLOR_MESSAGE);
        }

        return new TrackingArguments(mode, flags.get("--input"), flags.get("--output"),
                flags.get("--summary"), targetColor, threshold, fps, null, flags.get("--annotated"));
    }

    /**
     * Turns a comma separated list of class names into COCO category ids, for example
     * {@code person,traffic light}.
     *
     * @param list the value of --classes
     * @return the ids, in the order given, without repeats
     * @throws ArgumentException with {@link Problem#BAD_USAGE} for an empty list or a name that is not
     *         one of the 80 COCO classes
     */
    static java.util.Set<Integer> parseClasses(String list) throws ArgumentException {
        java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
        for (String name : list.split(",")) {
            if (name.isBlank()) {
                continue;
            }
            int id = CocoClasses.idOf(name);
            if (id < 0) {
                throw new ArgumentException(Problem.BAD_USAGE, "Unknown class: " + name.trim()
                        + " (use COCO class names such as person, car, cat, traffic light)\n" + TRACKING_USAGE);
            }
            ids.add(id);
        }
        if (ids.isEmpty()) {
            throw new ArgumentException(Problem.BAD_USAGE, "--classes needs at least one class name\n" + TRACKING_USAGE);
        }
        return ids;
    }

    /** The message for an --fps value that is not a number greater than zero. */
    static final String BAD_FPS_MESSAGE = "--fps must be a number greater than zero.";

    /** The message for a --box value that is not a valid x,y,w,h bounding box. */
    static final String BAD_BOX_MESSAGE = "--box must be four comma-separated integers x,y,w,h with w and h > 0 (e.g. 10,20,50,80).";

    /**
     * Parses a hex color string in RRGGBB format into a 24-bit integer (0xRRGGBB).
     *
     * The string must be exactly six hex digits. Integer.parseInt alone would also accept
     * things like "-1" or "FFF", which are not valid colors, so the format is checked first.
     *
     * @param hexColor the hex color string to parse
     * @return the parsed color as a 24-bit integer
     * @throws NumberFormatException if hexColor is null or not exactly six hex digits
     */
    public static int parseTargetColor(String hexColor) {
        if (hexColor == null || !HEX_COLOR.matcher(hexColor).matches()) {
            throw new NumberFormatException("Not an RRGGBB hex color: " + hexColor);
        }
        return Integer.parseInt(hexColor, 16);
    }

    /**
     * Parses a binarization threshold from a command-line argument string.
     *
     * @param thresholdArg the threshold string to parse
     * @return the parsed threshold
     * @throws NumberFormatException if thresholdArg is not a valid integer
     */
    public static int parseThreshold(String thresholdArg) {
        return Integer.parseInt(thresholdArg);
    }

    /**
     * Parses a bounding box from a {@code x,y,w,h} string.
     *
     * @param boxArg the string to parse, e.g. {@code "10,20,50,80"}
     * @return the parsed box
     * @throws NumberFormatException if the string is null, not four comma-separated integers, or
     *         the width or height is not positive
     */
    public static Box parseBox(String boxArg) {
        if (boxArg == null) throw new NumberFormatException("Box argument is null");
        String[] parts = boxArg.split(",", -1);
        if (parts.length != 4) throw new NumberFormatException("Not an x,y,w,h box: " + boxArg);
        int x = Integer.parseInt(parts[0].trim());
        int y = Integer.parseInt(parts[1].trim());
        int w = Integer.parseInt(parts[2].trim());
        int h = Integer.parseInt(parts[3].trim());
        if (w <= 0 || h <= 0) throw new NumberFormatException("Box w and h must be positive: " + boxArg);
        return new Box(x, y, w, h);
    }
}
