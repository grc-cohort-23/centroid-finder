import java.util.List;

/**
 * The tracks found in one sampled frame, with where that frame sits in the video.
 *
 * @param frameIndex the index of the frame in the video, counting every decoded frame from 0
 *        (not just the sampled ones), so it can be matched to the decoded frame
 * @param timestamp seconds since the start of the video
 * @param tracks the tracks present in this frame; empty when nothing was detected
 */
public record FrameTracks(int frameIndex, double timestamp, List<Track> tracks) {}
