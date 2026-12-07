package io.github.tonymythical.centroidFinder;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

public class ProcessingTimeEstimatorTest {

    private static final double DELTA = 1e-6;

    @Test
    void testEstimateWithResolutionAndFrameCount() {
        VideoMetadata meta = new VideoMetadata(1920, 1080, 21.054, 631);
        double expected = ProcessingTimeEstimator.BASE_STARTUP_SECONDS
            + (1920.0 * 1080.0 * 631.0 * ProcessingTimeEstimator.SECONDS_PER_PIXEL);
        assertEquals(expected, ProcessingTimeEstimator.estimateSeconds(meta), DELTA);
    }

    @Test
    void testEstimateFallsBackToDurationAndDefaultFpsWhenFramesMissing() {
        double estimated = ProcessingTimeEstimator.estimateSeconds(640, 480, 10.0, 0);
        double expected = ProcessingTimeEstimator.BASE_STARTUP_SECONDS
            + (640.0 * 480.0 * 10.0 * ProcessingTimeEstimator.DEFAULT_FPS * ProcessingTimeEstimator.SECONDS_PER_PIXEL);
        assertEquals(expected, estimated, DELTA);
    }

    @Test
    void testEstimateScalesWithResolutionAndLength() {
        double base = ProcessingTimeEstimator.estimateSeconds(640, 480, 10.0, 300)
            - ProcessingTimeEstimator.BASE_STARTUP_SECONDS;
        double doubleLength = ProcessingTimeEstimator.estimateSeconds(640, 480, 20.0, 600)
            - ProcessingTimeEstimator.BASE_STARTUP_SECONDS;
        double doubleWidth = ProcessingTimeEstimator.estimateSeconds(1280, 480, 10.0, 300)
            - ProcessingTimeEstimator.BASE_STARTUP_SECONDS;

        assertEquals(base * 2.0, doubleLength, DELTA);
        assertEquals(base * 2.0, doubleWidth, DELTA);
    }

    @Test
    void testEstimateRejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> ProcessingTimeEstimator.estimateSeconds(null));
        assertThrows(IllegalArgumentException.class, () -> ProcessingTimeEstimator.estimateSeconds(0, 100, 10.0, 300));
        assertThrows(IllegalArgumentException.class, () -> ProcessingTimeEstimator.estimateSeconds(100, -1, 10.0, 300));
        assertThrows(IllegalArgumentException.class, () -> ProcessingTimeEstimator.estimateSeconds(100, 100, 0.0, 0));
    }
}
