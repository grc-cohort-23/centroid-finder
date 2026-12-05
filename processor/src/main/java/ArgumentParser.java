import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Turns the raw String[] from main into a checked VideoProcessorArgs
 * Any bad input causes an IllegalArgumentException
 */
public class ArgumentParser {
    // Maximum possible RGB color distance, rounded up.
    private static final int MAX_THRESHOLD = 442;

    // Sampling interval used when none is given: one frame per second.
    public static final double DEFAULT_SAMPLE_SECONDS = 1.0;

/*
    * Allowed sampling interval, in seconds.
    * Below 0.1 a long video would take too long to process;
    * above 60 so few frames are checked that the results aren't useful.
*/
    public static final double MIN_SAMPLE_SECONDS = 0.1;
    public static final double MAX_SAMPLE_SECONDS = 60.0;

    public static final String USAGE =
        "Usage: java -jar videoprocessor.jar <inputPath> <outputCsv> <targetColor RRGGBB> <threshold> [sampleSeconds]";

    public VideoProcessorArgs parse(String[] args) {
        // The sampling interval is optional, so 4 or 5 arguments are allowed
        if (args == null || args.length < 4 || args.length > 5) {
            throw new IllegalArgumentException(USAGE);
        }

        String inputPath = args[0];
        String outputCsv = args[1];
        int targetColor = parseColor(args[2]);
        int threshold = parseThreshold(args[3]);

        double sampleSeconds = args.length == 5
    ? parseSampleSeconds(args[4])
    : DEFAULT_SAMPLE_SECONDS;

        if (!Files.isRegularFile(Path.of(inputPath))) {
            throw new IllegalArgumentException("Input video not found: " + inputPath);
        }
        return new VideoProcessorArgs(inputPath, outputCsv, targetColor, threshold, sampleSeconds);
    }

    private int parseColor(String text) {
        String hex = text.startsWith("#") ? text.substring(1) : text;

        if (!hex.matches("[0-9A-Fa-f]{6}")) {
            throw new IllegalArgumentException("Invalid target color: " + text);
        }
        return Integer.parseInt(hex, 16); 
    }

    // Converts the threshold string into an integer between 0 and 442.
private int parseThreshold(String text) {
    int threshold;

    try {
        threshold = Integer.parseInt(text);
    } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Invalid threshold: " + text);
    }

    if (threshold < 0 || threshold > MAX_THRESHOLD) {
        throw new IllegalArgumentException(
            "Threshold must be between 0 and " + MAX_THRESHOLD + ": " + text
        );
    }

    return threshold;
}


    /*
     * Converts the sampling interval into seconds, between 0.1 and 60.
     * Only plain decimals like "2" or "0.5" are accepted, so values such as
     * "NaN", "Infinity", "1e3", or "-1" are rejected before parsing.
     */
    private double parseSampleSeconds(String text) {
        if (!text.matches("\\d+(\\.\\d+)?")) {
            throw new IllegalArgumentException("Invalid sample interval: " + text);
        }

        double seconds = Double.parseDouble(text);

        if (seconds < MIN_SAMPLE_SECONDS || seconds > MAX_SAMPLE_SECONDS) {
            throw new IllegalArgumentException(
                "Sample interval must be between " + MIN_SAMPLE_SECONDS
                    + " and " + MAX_SAMPLE_SECONDS + " seconds: " + text
            );
        }

        return seconds;
    }
}
