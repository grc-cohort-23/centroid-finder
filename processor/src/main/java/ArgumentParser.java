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
        BAD_COLOR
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
}
