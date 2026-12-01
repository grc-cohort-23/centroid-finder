import java.util.ArrayList;
import java.util.List;

/**
 * An implementation of the VideoGroupFinder interface that samples frames out of a video
 * at a fixed time interval and finds the largest centroid in each sampled frame.
 *
 * This class reads frames from a VideoFrameGrabber and only processes a frame once its
 * timestamp reaches the next sampling target, since video frames do not always land on
 * exact interval boundaries. Each processed frame is passed to an ImageGroupFinder, which
 * returns its connected groups sorted largest first; the largest group's centroid becomes
 * that frame's result. If no group is found, the result's centroid is (-1, -1).
 */
public class SamplingVideoGroupFinder implements VideoGroupFinder {
    private final VideoFrameGrabber grabber;
    private final ImageGroupFinder imageGroupFinder;
    private final double intervalSeconds;

    /**
     * Constructs a SamplingVideoGroupFinder using the given frame source, image group
     * finder, and sampling interval.
     *
     * @param grabber the VideoFrameGrabber to pull frames from
     * @param imageGroupFinder the ImageGroupFinder used to find groups in a sampled frame
     * @param intervalSeconds the minimum number of seconds between sampled frames
     */
    public SamplingVideoGroupFinder(VideoFrameGrabber grabber, ImageGroupFinder imageGroupFinder, double intervalSeconds) {
        this.grabber = grabber;
        this.imageGroupFinder = imageGroupFinder;
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * Finds the largest centroid in each sampled frame of the video.
     *
     * Walks the video's frames in order, processing a frame once its timestamp is greater
     * than or equal to the next sampling target. After a processed frame the target becomes that
     * frame's own timestamp plus intervalSeconds, so two rows are never closer together than
     * intervalSeconds and a gap in the timestamps produces one row, not a burst. The cost is
     * that a frame arriving slightly late shifts all later samples by that lateness.
     *
     * @return a list of VideoResult, one per sampled frame, in the order the frames occur
     */
    @Override
    public List<VideoResult> findCentroids() {
        List<VideoResult> results = new ArrayList<>();
        double target = 0.0;

        while (grabber.hasNext()) {
            // Check the timestamp first so frames we skip are never converted to images.
            if (grabber.peekTimestamp() < target) {
                grabber.skipFrame();
                continue;
            }
            FrameData current = grabber.nextFrame();

            List<Group> groups = imageGroupFinder.findConnectedGroups(current.frame());

            Coordinate centroid = groups.isEmpty() ? new Coordinate(-1, -1) : groups.get(0).centroid();
            results.add(new VideoResult(current.timestamp(), centroid));

            // The next row is at least intervalSeconds after this one. Counting from the frame's
            // own timestamp (not from the old target) means a gap in the timestamps gives one
            // row, not a burst of rows until the target catches up. For frames that arrive on
            // schedule this is the same as before.
            target = current.timestamp() + intervalSeconds;
        }

        return results;
    }
}
