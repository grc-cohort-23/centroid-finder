import java.util.ArrayList;
import java.util.List;

/**
 * An implementation of the VideoGroupFinder interface that samples frames out of a video
 * at a fixed time interval and finds the largest centroid in each sampled frame.
 *
 * This class reads frames from a VideoFrameGrabber and only processes a frame once its
 * timestamp reaches the next sampling target, since video frames do not always land on
 * exact interval boundaries. Each processed frame goes to a Detector and then a Tracker, and
 * the centroid of the first track becomes that frame's result. If there is no track, the
 * result's centroid is (-1, -1). With the ColorDetector and SingleTargetTracker this is the
 * original pipeline: the largest group's centroid.
 */
public class SamplingVideoGroupFinder implements VideoGroupFinder {
    private final VideoFrameGrabber grabber;
    private final Detector detector;
    private final Tracker tracker;
    private final double intervalSeconds;

    /**
     * How much earlier than the target a frame may be and still be sampled. Timestamps and the
     * target are doubles, so a frame that is exactly on schedule (0.2 s after one at 0.1 s) can
     * compare as a hair too early and be skipped, which at 10 frames per second dropped a third
     * of the frames. A microsecond is far below any real frame spacing.
     */
    private static final double TIMESTAMP_TOLERANCE = 1e-6;

    /**
     * Constructs a SamplingVideoGroupFinder for the color pipeline: the image group finder is
     * wrapped in a ColorDetector and the largest group is followed by a SingleTargetTracker.
     *
     * @param grabber the VideoFrameGrabber to pull frames from
     * @param imageGroupFinder the ImageGroupFinder used to find groups in a sampled frame
     * @param intervalSeconds the minimum number of seconds between sampled frames
     */
    public SamplingVideoGroupFinder(VideoFrameGrabber grabber, ImageGroupFinder imageGroupFinder, double intervalSeconds) {
        this(grabber, new ColorDetector(imageGroupFinder), new SingleTargetTracker(), intervalSeconds);
    }

    /**
     * Constructs a SamplingVideoGroupFinder using the given frame source, detector, tracker,
     * and sampling interval.
     *
     * @param grabber the VideoFrameGrabber to pull frames from
     * @param detector finds the things of interest in a sampled frame
     * @param tracker turns the detections into tracks; use a new one for each video
     * @param intervalSeconds the minimum number of seconds between sampled frames
     */
    public SamplingVideoGroupFinder(VideoFrameGrabber grabber, Detector detector, Tracker tracker, double intervalSeconds) {
        this.grabber = grabber;
        this.detector = detector;
        this.tracker = tracker;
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
        for (FrameTracks frame : trackFrames().frames()) {
            Coordinate centroid = frame.tracks().isEmpty()
                    ? new Coordinate(-1, -1)
                    : frame.tracks().get(0).detection().centroid();
            results.add(new VideoResult(frame.timestamp(), centroid));
        }
        return results;
    }

    /**
     * Runs the detector and tracker over the sampled frames and keeps every track, not just the
     * first one. {@link #findCentroids()} is built on this, so both use the same sampling rule
     * (see findCentroids).
     *
     * @return the tracks in each sampled frame, plus the video's size and duration
     */
    public TrackingResult trackFrames() {
        return trackFrames(null);
    }

    /**
     * Same as {@link #trackFrames()}, and also hands every sampled frame, with the tracks found in
     * it, to a listener (for example the writer of the annotated video).
     *
     * @param listener called once per sampled frame after the tracker has run, or null for none
     * @return the tracks in each sampled frame, plus the video's size and duration
     */
    public TrackingResult trackFrames(FrameListener listener) {
        List<FrameTracks> frames = new ArrayList<>();
        double target = 0.0;
        int frameIndex = 0;
        int width = 0;
        int height = 0;
        double lastTimestamp = 0.0;

        while (grabber.hasNext()) {
            // Check the timestamp first so frames we skip are never converted to images.
            double peeked = grabber.peekTimestamp();
            lastTimestamp = peeked;
            if (peeked < target - TIMESTAMP_TOLERANCE) {
                grabber.skipFrame();
                frameIndex++;
                continue;
            }
            FrameData current = grabber.nextFrame();
            if (frames.isEmpty()) {
                width = current.frame().getWidth();
                height = current.frame().getHeight();
            }

            List<Detection> detections = detector.detect(current.frame());
            List<Track> tracks = tracker.update(current.timestamp(), detections);
            FrameTracks sampled = new FrameTracks(frameIndex, current.timestamp(), tracks);
            frames.add(sampled);
            if (listener != null) {
                listener.onFrame(current.frame(), sampled);
            }
            frameIndex++;

            // The next row is at least intervalSeconds after this one. Counting from the frame's
            // own timestamp (not from the old target) means a gap in the timestamps gives one
            // row, not a burst of rows until the target catches up. For frames that arrive on
            // schedule this is the same as before.
            target = current.timestamp() + intervalSeconds;
        }

        return new TrackingResult(frames, width, height, lastTimestamp);
    }
}
