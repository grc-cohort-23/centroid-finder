import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Finds the things of interest in one frame, with no memory of earlier frames.
 *
 * Every tracking mode is a Detector plus a Tracker: the detector says what is in this frame,
 * and the tracker decides which detections are the same object over time.
 */
public interface Detector {

    /**
     * Finds the things of interest in one frame.
     *
     * @param frame the decoded video frame
     * @return the detections in this frame, strongest first (the color detector orders them
     *         largest group first); empty when nothing was found
     */
    public List<Detection> detect(BufferedImage frame);
}
