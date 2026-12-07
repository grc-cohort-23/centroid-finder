import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes the summary JSON (version 1) described in docs/planning/tracksFormat.md: the mode and
 * its parameters, the video's size, the sampling rate, one entry per track, and a count of tracks
 * per label.
 *
 * The JSON is built by hand because the file is small and fixed, and the processor has no JSON
 * library. Only the mode and label strings can contain characters that need escaping.
 */
public class SummaryJsonWriter {
    /** The summary format version. A reader that sees another number should show an error. */
    static final int VERSION = 1;

    private final String outputPath;

    /**
     * Constructs a writer for the given file.
     *
     * @param outputPath the path of the summary JSON to write
     */
    public SummaryJsonWriter(String outputPath) {
        this.outputPath = outputPath;
    }

    /**
     * Writes the summary to the output file.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object, for example {"threshold":100}
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @throws FileNotFoundException if the output path cannot be opened for writing
     */
    public void write(String mode, String paramsJson, double fps, TrackingResult result) throws FileNotFoundException {
        write(mode, paramsJson, fps, result, null);
    }

    /**
     * Writes the summary to the output file, naming the annotated video that was written next to it.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object, for example {"threshold":100}
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @param annotatedVideo the file name of the annotated video, or null when none was written
     * @throws FileNotFoundException if the output path cannot be opened for writing
     */
    public void write(String mode, String paramsJson, double fps, TrackingResult result, String annotatedVideo)
            throws FileNotFoundException {
        write(mode, paramsJson, fps, result, annotatedVideo, null);
    }

    /**
     * Writes the summary to the output file, with the line crossings the cars mode counted.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @param annotatedVideo the file name of the annotated video, or null when none was written
     * @param crossings the crossings counted for a counting line, or null when there was no line
     * @throws FileNotFoundException if the output path cannot be opened for writing
     */
    public void write(String mode, String paramsJson, double fps, TrackingResult result, String annotatedVideo,
            LineCounter.Crossings crossings) throws FileNotFoundException {
        try (PrintWriter writer = new PrintWriter(outputPath)) {
            writer.print(toJson(mode, paramsJson, fps, result, annotatedVideo, crossings));
        }
    }

    /** What is known about one track once the whole video has been seen. */
    private static final class TrackStats {
        final int id;
        final String label;
        final double firstSeen;
        double lastSeen;
        int frames = 0;
        double confidenceSum = 0;

        TrackStats(int id, String label, double firstSeen) {
            this.id = id;
            this.label = label;
            this.firstSeen = firstSeen;
            this.lastSeen = firstSeen;
        }
    }

    /**
     * Builds the summary JSON text.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @return the JSON document, ending with a newline
     */
    static String toJson(String mode, String paramsJson, double fps, TrackingResult result) {
        return toJson(mode, paramsJson, fps, result, null);
    }

    /**
     * Builds the summary JSON text, naming the annotated video if one was written.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @param annotatedVideo the file name of the annotated video, or null when none was written
     * @return the JSON document, ending with a newline
     */
    static String toJson(String mode, String paramsJson, double fps, TrackingResult result, String annotatedVideo) {
        return toJson(mode, paramsJson, fps, result, annotatedVideo, null);
    }

    /**
     * Builds the summary JSON text, with a {@code crossings} object when a counting line was used. The key is
     * left out entirely otherwise, so a reader of format version 1 that does not know it is not affected:
     * {@code "crossings": { "line": "x1,y1,x2,y2", "left_to_right": N, "right_to_left": M, "by_label": { ... } }}.
     *
     * @param mode the tracking mode id
     * @param paramsJson the mode's parameters as the text of a JSON object
     * @param fps the sampling rate the run used
     * @param result what the tracking run found
     * @param annotatedVideo the file name of the annotated video, or null when none was written
     * @param crossings the crossings counted for a counting line, or null when there was no line
     * @return the JSON document, ending with a newline
     */
    static String toJson(String mode, String paramsJson, double fps, TrackingResult result, String annotatedVideo,
            LineCounter.Crossings crossings) {
        Map<Integer, TrackStats> tracks = new TreeMap<>();
        for (FrameTracks frame : result.frames()) {
            for (Track track : frame.tracks()) {
                TrackStats stats = tracks.computeIfAbsent(track.id(),
                        id -> new TrackStats(id, track.detection().label(), frame.timestamp()));
                stats.lastSeen = frame.timestamp();
                stats.frames++;
                stats.confidenceSum += track.detection().confidence();
            }
        }

        // Distinct tracks per label: a car seen for 5 seconds counts once.
        Map<String, Integer> counts = new TreeMap<>();
        for (TrackStats stats : tracks.values()) {
            counts.merge(stats.label, 1, Integer::sum);
        }

        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"version\": ").append(VERSION).append(",\n");
        json.append("  \"mode\": ").append(quote(mode)).append(",\n");
        json.append("  \"params\": ").append(paramsJson).append(",\n");
        json.append(String.format(Locale.US, "  \"video\": { \"width\": %d, \"height\": %d, \"duration\": %.2f },\n",
                result.width(), result.height(), result.duration()));
        json.append(String.format(Locale.US, "  \"sampling\": { \"fps\": %s, \"frames_sampled\": %d },\n",
                number(fps), result.frames().size()));

        json.append("  \"tracks\": [");
        String separator = "\n";
        for (TrackStats stats : tracks.values()) {
            json.append(separator);
            json.append(String.format(Locale.US,
                    "    { \"id\": %d, \"label\": %s, \"first_seen\": %.2f, \"last_seen\": %.2f, \"frames\": %d, \"avg_confidence\": %.2f }",
                    stats.id, quote(stats.label), stats.firstSeen, stats.lastSeen, stats.frames,
                    stats.confidenceSum / stats.frames));
            separator = ",\n";
        }
        json.append(tracks.isEmpty() ? "],\n" : "\n  ],\n");

        Map<String, Integer> orderedCounts = new LinkedHashMap<>(counts);
        json.append("  \"counts\": {");
        String countSeparator = " ";
        for (Map.Entry<String, Integer> entry : orderedCounts.entrySet()) {
            json.append(countSeparator).append(quote(entry.getKey())).append(": ").append(entry.getValue());
            countSeparator = ", ";
        }
        json.append(orderedCounts.isEmpty() ? "},\n" : " },\n");

        if (crossings != null) {
            json.append("  \"crossings\": { \"line\": ").append(quote(crossings.line().asText()))
                    .append(", \"left_to_right\": ").append(crossings.leftToRight())
                    .append(", \"right_to_left\": ").append(crossings.rightToLeft())
                    .append(", \"by_label\": {");
            String labelSeparator = " ";
            for (Map.Entry<String, int[]> entry : crossings.byLabel().entrySet()) {
                json.append(labelSeparator).append(quote(entry.getKey()))
                        .append(": { \"left_to_right\": ").append(entry.getValue()[0])
                        .append(", \"right_to_left\": ").append(entry.getValue()[1]).append(" }");
                labelSeparator = ", ";
            }
            json.append(crossings.byLabel().isEmpty() ? "} },\n" : " } },\n");
        }

        json.append("  \"backend\": \"cpu\",\n");
        json.append("  \"annotated_video\": ").append(annotatedVideo == null ? "null" : quote(annotatedVideo)).append("\n");
        json.append("}\n");
        return json.toString();
    }

    /**
     * Formats a number without a pointless ".0" for whole values, so fps 10 prints as 10.
     *
     * @param value the number to print
     * @return the number as JSON text
     */
    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /**
     * Wraps text in double quotes, escaping what JSON requires.
     *
     * @param text the text to quote
     * @return a JSON string literal
     */
    static String quote(String text) {
        StringBuilder quoted = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                case '\t' -> quoted.append("\\t");
                default -> {
                    if (c < 0x20) {
                        quoted.append(String.format("\\u%04x", (int) c));
                    } else {
                        quoted.append(c);
                    }
                }
            }
        }
        return quoted.append('"').toString();
    }
}
