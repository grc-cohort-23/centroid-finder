import java.io.FileNotFoundException;
import java.io.PrintWriter;
import java.util.Locale;

/**
 * Writes the tracks CSV described in docs/planning/tracksFormat.md: a header row, then one row
 * per track per sampled frame. A frame with no tracks has no rows.
 *
 * This is the format every tracking mode writes. The older {@link VideoResultWriter} (just
 * {@code timestamp,x,y}, no header) is still what {@link VideoSummaryApp} writes.
 */
public class TracksCsvWriter {
    /** The header row, in the order of the columns. */
    static final String HEADER = "timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h";

    private final String outputPath;

    /**
     * Constructs a writer for the given file.
     *
     * @param outputPath the path of the tracks CSV to write
     */
    public TracksCsvWriter(String outputPath) {
        this.outputPath = outputPath;
    }

    /**
     * Writes the header and every track of every sampled frame, in frame order, then track id order.
     *
     * @param result what the tracking run found
     * @throws FileNotFoundException if the output path cannot be opened for writing
     */
    public void write(TrackingResult result) throws FileNotFoundException {
        try (PrintWriter writer = new PrintWriter(outputPath)) {
            // "\n" on every platform: the format promises it, and println would write CRLF on Windows.
            writer.print(HEADER + "\n");
            for (FrameTracks frame : result.frames()) {
                frame.tracks().stream()
                        .sorted(java.util.Comparator.comparingInt(Track::id))
                        .forEach(track -> writer.print(row(frame, track) + "\n"));
            }
        }
    }

    /**
     * Formats one CSV row.
     *
     * @param frame the sampled frame the track appears in
     * @param track the track in that frame
     * @return the row, without a line ending
     */
    static String row(FrameTracks frame, Track track) {
        Detection detection = track.detection();
        Box box = detection.box();
        // Locale.US keeps the decimal point as "." regardless of the machine's locale.
        return String.format(Locale.US, "%.2f,%d,%d,%s,%.2f,%d,%d,%d,%d,%d,%d",
                frame.timestamp(), frame.frameIndex(), track.id(), detection.label(), detection.confidence(),
                detection.centroid().x(), detection.centroid().y(),
                box.x(), box.y(), box.width(), box.height());
    }
}
