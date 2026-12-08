import java.util.List;

/**
 * Turns each frame's detections into tracks with stable ids. A Tracker remembers earlier frames,
 * so a new one is needed for each video and frames must be passed in time order.
 */
public interface Tracker {

    /**
     * Matches this frame's detections to the objects the tracker already knows about.
     *
     * @param timestamp seconds since the start of the video
     * @param detections what the Detector found in this frame
     * @return the tracks present in this frame; empty when there are none
     */
    public List<Track> update(double timestamp, List<Detection> detections);
}
