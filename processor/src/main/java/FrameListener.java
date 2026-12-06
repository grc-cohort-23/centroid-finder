import java.awt.image.BufferedImage;

/**
 * Something that wants to see each sampled frame together with the tracks found in it, such as
 * the writer of the annotated video.
 *
 * {@link SamplingVideoGroupFinder#trackFrames(FrameListener)} calls it once per sampled frame,
 * after the detector and tracker have run, in time order.
 */
@FunctionalInterface
public interface FrameListener {

    /**
     * Receives one sampled frame.
     *
     * @param image the decoded, upright frame (do not change it; the detector has already used it)
     * @param frame the tracks found in this frame and where the frame sits in the video
     */
    void onFrame(BufferedImage image, FrameTracks frame);
}
