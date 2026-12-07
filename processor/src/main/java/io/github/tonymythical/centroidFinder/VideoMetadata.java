package io.github.tonymythical.centroidFinder;

/**
 * Immutable metadata describing a video's dimensions, duration, and frame count.
 *
 * @param width frame width in pixels
 * @param height frame height in pixels
 * @param durationSeconds total video duration in seconds
 * @param totalFrames total number of frames in the video track
 */
public record VideoMetadata(int width, int height, double durationSeconds, int totalFrames) {}
