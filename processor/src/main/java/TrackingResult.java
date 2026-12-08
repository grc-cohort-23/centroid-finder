import java.util.List;

/**
 * Everything one tracking run learned about a video: the tracks in each sampled frame, plus the
 * facts about the video that the summary JSON reports.
 *
 * @param frames one entry per sampled frame, in time order (frames with no detections included)
 * @param width the width in pixels of the decoded frames, or 0 if no frame was sampled
 * @param height the height in pixels of the decoded frames, or 0 if no frame was sampled
 * @param duration seconds from the start of the video to the last frame seen, or 0.0 for an
 *        empty video
 */
public record TrackingResult(List<FrameTracks> frames, int width, int height, double duration) {}
