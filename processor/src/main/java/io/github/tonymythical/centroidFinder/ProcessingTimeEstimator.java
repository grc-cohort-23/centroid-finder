package io.github.tonymythical.centroidFinder;

/**
 * Estimates full-video centroid processing duration from video resolution and length.
 */
public final class ProcessingTimeEstimator {

    /** Calibrated average decoding + binarization + DFS time per pixel in seconds. */
    public static final double SECONDS_PER_PIXEL = 7.3e-8;

    /** Approximate JVM and JCodec initialization overhead in seconds. */
    public static final double BASE_STARTUP_SECONDS = 0.5;

    /** Fallback frame rate used when total frame count is unavailable. */
    public static final double DEFAULT_FPS = 30.0;

    private ProcessingTimeEstimator() {}

    /**
     * Estimates processing duration in seconds from {@link VideoMetadata}.
     *
     * @param metadata the video dimensions and length metadata
     * @return estimated processing time in seconds
     * @throws IllegalArgumentException if metadata is null or dimensions/length are non-positive
     */
    public static double estimateSeconds(VideoMetadata metadata) {
        if (metadata == null) {
            throw new IllegalArgumentException("Video metadata cannot be null.");
        }
        return estimateSeconds(
            metadata.width(),
            metadata.height(),
            metadata.durationSeconds(),
            metadata.totalFrames()
        );
    }

    /**
     * Estimates processing duration in seconds using resolution multiplied by video length.
     *
     * @param width frame width in pixels (must be positive)
     * @param height frame height in pixels (must be positive)
     * @param durationSeconds video duration in seconds
     * @param totalFrames total frame count; if {@code <= 0}, estimated as {@code durationSeconds * DEFAULT_FPS}
     * @return estimated processing time in seconds
     * @throws IllegalArgumentException if dimensions are non-positive or neither duration nor frame count is positive
     */
    public static double estimateSeconds(int width, int height, double durationSeconds, int totalFrames) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Video width and height must be positive.");
        }
        if (totalFrames <= 0 && durationSeconds <= 0.0) {
            throw new IllegalArgumentException("Video duration or frame count must be positive.");
        }

        double effectiveFrames = totalFrames > 0 ? totalFrames : durationSeconds * DEFAULT_FPS;
        double pixelsPerFrame = (double) width * height;
        return BASE_STARTUP_SECONDS + pixelsPerFrame * effectiveFrames * SECONDS_PER_PIXEL;
    }
}
