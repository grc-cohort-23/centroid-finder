import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Counts how many tracked objects cross a {@link Line}, in each direction, as the frames go by.
 *
 * It is a {@link FrameListener}: {@code TrackingApp} gives it every sampled frame in order, and it follows
 * each track's center from frame to frame. A track crosses the line when its center moves from one side of
 * the line to the other <em>and</em> the path it took passes through the line's two end points, not past
 * them (a car that goes around the end of a short line has not crossed it).
 *
 * <ul>
 *   <li>A track that first shows up is only noted; it counts nothing until it moves to the other side.</li>
 *   <li>A center exactly on the line keeps the last known side, so the crossing is counted when it leaves.</li>
 *   <li>A track that wobbles back and forth over the line counts every crossing, in whichever direction.</li>
 *   <li>Each crossing is counted under the label the detection had in that frame.</li>
 * </ul>
 */
public final class LineCounter implements FrameListener {

    /** What is known about one track: where its center was last, which side that was, and the side value. */
    private static final class TrackState {
        double x;
        double y;
        double sideValue;
        int side;

        TrackState(double x, double y, double sideValue, int side) {
            this.x = x;
            this.y = y;
            this.sideValue = sideValue;
            this.side = side;
        }
    }

    /**
     * The crossings counted so far.
     *
     * @param line the line that was watched
     * @param leftToRight crossings from the line's left-hand side to its right-hand side
     * @param rightToLeft crossings from the line's right-hand side to its left-hand side
     * @param byLabel for each label, {left to right, right to left}, in label order
     */
    public record Crossings(Line line, int leftToRight, int rightToLeft, Map<String, int[]> byLabel) {}

    private final Line line;
    private final Map<Integer, TrackState> states = new HashMap<>();
    private final Map<String, int[]> byLabel = new TreeMap<>();
    private int leftToRight;
    private int rightToLeft;

    /**
     * @param line the line to count crossings of
     */
    public LineCounter(Line line) {
        this.line = line;
    }

    /**
     * Follows every track in one sampled frame and counts the crossings it completed.
     *
     * @param image the decoded frame (not used)
     * @param frame the tracks found in it
     */
    @Override
    public void onFrame(BufferedImage image, FrameTracks frame) {
        for (Track track : frame.tracks()) {
            follow(track);
        }
    }

    private void follow(Track track) {
        Coordinate center = track.detection().centroid();
        double px = center.x();
        double py = center.y();
        double sideValue = line.side(px, py);
        int side = Double.compare(sideValue, 0.0);

        TrackState state = states.get(track.id());
        if (state == null) {
            states.put(track.id(), new TrackState(px, py, sideValue, side));
            return;
        }

        if (side != 0 && state.side != 0 && side != state.side && passesThroughTheLine(state, px, py, sideValue)) {
            if (state.side < 0) {
                leftToRight++;
                tally(track.detection().label(), 0);
            } else {
                rightToLeft++;
                tally(track.detection().label(), 1);
            }
        }
        if (side != 0) {
            state.side = side;
        }
        state.x = px;
        state.y = py;
        state.sideValue = sideValue;
    }

    /**
     * Says whether the straight move from the track's last center to the new one meets the line between its
     * end points. The move is known to go from one side of the (endless) line to the other, so it meets the
     * endless line exactly once; this checks that the meeting point is within the segment.
     */
    private boolean passesThroughTheLine(TrackState from, double toX, double toY, double toSideValue) {
        double along = from.sideValue / (from.sideValue - toSideValue);
        double meetX = from.x + along * (toX - from.x);
        double meetY = from.y + along * (toY - from.y);
        double dx = line.x2() - line.x1();
        double dy = line.y2() - line.y1();
        double t = ((meetX - line.x1()) * dx + (meetY - line.y1()) * dy) / (dx * dx + dy * dy);
        return t >= 0.0 && t <= 1.0;
    }

    private void tally(String label, int direction) {
        byLabel.computeIfAbsent(label, k -> new int[2])[direction]++;
    }

    /**
     * The line being watched.
     *
     * @return the line
     */
    public Line line() {
        return line;
    }

    /**
     * Crossings from the line's left-hand side to its right-hand side so far.
     *
     * @return the count
     */
    public int leftToRight() {
        return leftToRight;
    }

    /**
     * Crossings from the line's right-hand side to its left-hand side so far.
     *
     * @return the count
     */
    public int rightToLeft() {
        return rightToLeft;
    }

    /**
     * The crossings counted so far, with the counts for each label.
     *
     * @return a snapshot
     */
    public Crossings result() {
        Map<String, int[]> copy = new TreeMap<>();
        byLabel.forEach((label, counts) -> copy.put(label, counts.clone()));
        return new Crossings(line, leftToRight, rightToLeft, copy);
    }
}
