import java.util.List;

/**
 * Today's tracking behavior: follow one target, the strongest detection in each frame.
 *
 * It keeps no history. The first detection (the largest group for the color detector) becomes
 * track 1 and the others are ignored, so a frame with no detections has no track.
 */
public class SingleTargetTracker implements Tracker {
    /** The only id this tracker hands out. */
    public static final int TARGET_ID = 1;

    /**
     * Picks the first detection as the target.
     *
     * @param timestamp seconds since the start of the video (unused: there is no history)
     * @param detections what the detector found in this frame, strongest first
     * @return a single track with id 1, or an empty list when there are no detections
     */
    @Override
    public List<Track> update(double timestamp, List<Detection> detections) {
        if (detections.isEmpty()) {
            return List.of();
        }
        return List.of(new Track(TARGET_ID, detections.get(0)));
    }
}
