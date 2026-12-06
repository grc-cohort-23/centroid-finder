import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link AnnotatedVideoWriter}: it writes a video that decodes again, with the frame
 * count and size expected, and with the box and label of a track drawn in the track's color.
 * H.264 is lossy, so colors are compared with a tolerance.
 */
public class AnnotatedVideoWriterTest {

    private static final int FPS = 10;

    /** A black frame; 161 x 121 on purpose, because H.264 needs even sizes and the writer must cope. */
    private static BufferedImage blackFrame() {
        BufferedImage image = new BufferedImage(161, 121, BufferedImage.TYPE_3BYTE_BGR);
        return image;
    }

    private static FrameTracks oneTrack(int index) {
        Detection detection = new Detection("target", 1.0, new Coordinate(60, 40), 800, new Box(40, 30, 40, 20));
        return new FrameTracks(index, index / (double) FPS, List.of(new Track(1, detection)));
    }

    private static boolean isCloseTo(int rgb, Color wanted, int tolerance) {
        return Math.abs(((rgb >> 16) & 0xFF) - wanted.getRed()) <= tolerance
                && Math.abs(((rgb >> 8) & 0xFF) - wanted.getGreen()) <= tolerance
                && Math.abs((rgb & 0xFF) - wanted.getBlue()) <= tolerance;
    }

    private static boolean anyPixelCloseTo(BufferedImage image, Color wanted, int x0, int y0, int x1, int y1) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (isCloseTo(image.getRGB(x, y), wanted, 45)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A copy of a decoded frame: the grabber reuses one image for every frame it hands out. */
    private static BufferedImage copyOf(BufferedImage frame) {
        BufferedImage copy = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
        copy.getGraphics().drawImage(frame, 0, 0, null);
        return copy;
    }

    private static List<BufferedImage> readAllFrames(String path) throws Exception {
        List<BufferedImage> frames = new java.util.ArrayList<>();
        try (FfmpegVideoFrameGrabber grabber = new FfmpegVideoFrameGrabber(path)) {
            while (grabber.hasNext()) {
                frames.add(copyOf(grabber.nextFrame().frame()));
            }
        }
        return frames;
    }

    // One frame in gives one frame out, the size is rounded down to even, and the track is drawn
    @Test
    void writesAVideoThatDecodesWithTheTrackDrawnOnIt(@TempDir Path dir) throws Exception {
        String path = dir.resolve("annotated.mp4").toString();

        try (AnnotatedVideoWriter writer = new AnnotatedVideoWriter(path, FPS)) {
            for (int i = 0; i < 3; i++) {
                writer.onFrame(blackFrame(), oneTrack(i));
            }
            assertTrue(writer.hasOutput());
        }

        List<BufferedImage> frames = readAllFrames(path);
        assertEquals(3, frames.size());
        assertEquals(160, frames.get(0).getWidth());
        assertEquals(120, frames.get(0).getHeight());
        // The label above the box is filled with the track's color; far from the box it is still black.
        assertTrue(anyPixelCloseTo(frames.get(1), AnnotatedVideoWriter.colorFor(1), 55, 18, 65, 28),
                "the label of track 1 should be drawn above its box");
        assertFalse(anyPixelCloseTo(frames.get(1), AnnotatedVideoWriter.colorFor(1), 130, 90, 150, 110),
                "pixels far from the box should stay black");
    }

    // The frame rate is the sampling rate, so 10 frames last one second
    @Test
    void playsAtTheSamplingRate(@TempDir Path dir) throws Exception {
        String path = dir.resolve("annotated.mp4").toString();

        try (AnnotatedVideoWriter writer = new AnnotatedVideoWriter(path, FPS)) {
            for (int i = 0; i < 10; i++) {
                writer.onFrame(blackFrame(), oneTrack(i));
            }
        }

        try (FfmpegVideoFrameGrabber grabber = new FfmpegVideoFrameGrabber(path)) {
            double last = 0;
            while (grabber.hasNext()) {
                last = grabber.nextFrame().timestamp();
            }
            assertEquals(0.9, last, 0.02);
        }
    }

    // A video with no sampled frames makes no file, and the writer says so
    @Test
    void noFramesMeansNoFile(@TempDir Path dir) {
        Path path = dir.resolve("annotated.mp4");

        try (AnnotatedVideoWriter writer = new AnnotatedVideoWriter(path.toString(), FPS)) {
            assertFalse(writer.hasOutput());
        }

        assertFalse(Files.exists(path));
    }

    // A frame with no tracks is still written, as a plain frame
    @Test
    void framesWithoutTracksAreWrittenToo(@TempDir Path dir) throws Exception {
        String path = dir.resolve("annotated.mp4").toString();

        try (AnnotatedVideoWriter writer = new AnnotatedVideoWriter(path, FPS)) {
            writer.onFrame(blackFrame(), new FrameTracks(0, 0.0, List.of()));
        }

        assertEquals(1, readAllFrames(path).size());
    }

    // A path in a folder that does not exist is reported as a write failure, not a crash
    @Test
    void anUnwritablePathThrowsOutputWriteException(@TempDir Path dir) {
        String path = dir.resolve("missing-folder").resolve("annotated.mp4").toString();

        try (AnnotatedVideoWriter writer = new AnnotatedVideoWriter(path, FPS)) {
            assertThrows(OutputWriteException.class, () -> writer.onFrame(blackFrame(), oneTrack(0)));
        }
    }

    // fileName keeps only the last part of the path, which is what the summary reports
    @Test
    void fileNameDropsTheFolders() {
        assertEquals("job-1.annotated.mp4",
                new AnnotatedVideoWriter(Path.of("results", "job-1.annotated.mp4").toString(), FPS).fileName());
    }

    // The same id always gets the same color, and neighbouring ids differ
    @Test
    void colorsAreStablePerTrackId() {
        assertEquals(AnnotatedVideoWriter.colorFor(1), AnnotatedVideoWriter.colorFor(9));
        assertNotEquals(AnnotatedVideoWriter.colorFor(1), AnnotatedVideoWriter.colorFor(2));
    }
}
