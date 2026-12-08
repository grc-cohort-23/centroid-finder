import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that {@link FfmpegVideoFrameGrabber} hands out upright frames for a clip that carries a
 * display rotation, the way iPhone clips recorded in portrait do.
 *
 * The test video is {@code processor/sampleInput/ball.mp4} (160 by 120, one red square on black)
 * copied to a temp folder with the rotation matrix in its track header changed. That keeps the
 * repo to one video fixture, and the square's position in the rotated frame says which way the
 * grabber turned it.
 */
public class FfmpegVideoFrameGrabberRotationTest {

    private static final int FIXED_ONE = 0x10000;

    // The 3x3 transform matrix of an MP4 track, as written by ffmpeg for each display rotation
    // (verified with `ffmpeg -display_rotation`): { a, b, u, c, d, v, x, y, w }, 16.16 fixed point
    // apart from the last column.
    private static final int[] MATRIX_ROTATED_90_COUNTER_CLOCKWISE = {0, -FIXED_ONE, 0, FIXED_ONE, 0, 0, 0, 0, 0x40000000};
    private static final int[] MATRIX_ROTATED_90_CLOCKWISE = {0, FIXED_ONE, 0, -FIXED_ONE, 0, 0, 0, 0, 0x40000000};
    private static final int[] MATRIX_ROTATED_180 = {-FIXED_ONE, 0, 0, 0, -FIXED_ONE, 0, 0, 0, 0x40000000};

    // Where the red square sits in the original 160 x 120 frame: its centre is about (29.5, 59.5).
    private static final double BALL_X = 29.5;
    private static final double BALL_Y = 59.5;
    private static final int WIDTH = 160;
    private static final int HEIGHT = 120;

    /** Copies ball.mp4 into {@code folder} with a different rotation matrix in its (first) track header. */
    private static String rotatedCopy(Path folder, String name, int[] matrix) throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(FfmpegVideoFrameGrabberTest.fixtureVideoPath()));
        int tkhd = indexOf(bytes, "tkhd");
        assertTrue(tkhd > 0, "the fixture should have a track header");
        // The matrix starts 44 bytes after the start of the "tkhd" tag (version 0 header).
        ByteBuffer buffer = ByteBuffer.wrap(bytes, tkhd + 44, 36);
        for (int value : matrix) {
            buffer.putInt(value);
        }
        Path copy = folder.resolve(name);
        Files.write(copy, bytes);
        return copy.toString();
    }

    private static int indexOf(byte[] bytes, String tag) {
        byte[] wanted = tag.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        for (int i = 0; i + wanted.length <= bytes.length; i++) {
            boolean match = true;
            for (int j = 0; j < wanted.length && match; j++) {
                match = bytes[i + j] == wanted[j];
            }
            if (match) {
                return i;
            }
        }
        return -1;
    }

    /** The centre of the red pixels in the image, as {x, y}. */
    private static double[] redCentre(BufferedImage image) {
        double sumX = 0;
        double sumY = 0;
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int red = (rgb >> 16) & 0xFF;
                int green = (rgb >> 8) & 0xFF;
                int blue = rgb & 0xFF;
                if (red > 200 && green < 80 && blue < 80) {
                    sumX += x;
                    sumY += y;
                    count++;
                }
            }
        }
        assertTrue(count > 0, "the red square should be visible in the frame");
        return new double[] {sumX / count, sumY / count};
    }

    private static BufferedImage firstFrame(String path) throws Exception {
        try (FfmpegVideoFrameGrabber grabber = new FfmpegVideoFrameGrabber(path)) {
            return grabber.nextFrame().frame();
        }
    }

    @Test
    void anUnrotatedVideoIsLeftAlone() throws Exception {
        BufferedImage frame = firstFrame(FfmpegVideoFrameGrabberTest.fixtureVideoPath());

        assertEquals(WIDTH, frame.getWidth());
        assertEquals(HEIGHT, frame.getHeight());
        double[] centre = redCentre(frame);
        assertEquals(BALL_X, centre[0], 1.0);
        assertEquals(BALL_Y, centre[1], 1.0);
    }

    @Test
    void aVideoFlaggedNinetyDegreesCounterClockwiseComesOutTurnedCounterClockwise(@TempDir Path folder) throws Exception {
        BufferedImage frame = firstFrame(rotatedCopy(folder, "ccw90.mp4", MATRIX_ROTATED_90_COUNTER_CLOCKWISE));

        assertEquals(HEIGHT, frame.getWidth());
        assertEquals(WIDTH, frame.getHeight());
        // (x, y) goes to (y, width - 1 - x); ffmpeg's own autorotate puts the square at (59.5, 129.5).
        double[] centre = redCentre(frame);
        assertEquals(BALL_Y, centre[0], 1.0);
        assertEquals(WIDTH - 1 - BALL_X, centre[1], 1.0);
    }

    @Test
    void aPortraitPhoneClipFlaggedMinusNinetyComesOutTurnedClockwise(@TempDir Path folder) throws Exception {
        BufferedImage frame = firstFrame(rotatedCopy(folder, "cw90.mp4", MATRIX_ROTATED_90_CLOCKWISE));

        assertEquals(HEIGHT, frame.getWidth());
        assertEquals(WIDTH, frame.getHeight());
        // (x, y) goes to (height - 1 - y, x).
        double[] centre = redCentre(frame);
        assertEquals(HEIGHT - 1 - BALL_Y, centre[0], 1.0);
        assertEquals(BALL_X, centre[1], 1.0);
    }

    @Test
    void aVideoFlagged180ComesOutUpsideDown(@TempDir Path folder) throws Exception {
        BufferedImage frame = firstFrame(rotatedCopy(folder, "r180.mp4", MATRIX_ROTATED_180));

        assertEquals(WIDTH, frame.getWidth());
        assertEquals(HEIGHT, frame.getHeight());
        double[] centre = redCentre(frame);
        assertEquals(WIDTH - 1 - BALL_X, centre[0], 1.0);
        assertEquals(HEIGHT - 1 - BALL_Y, centre[1], 1.0);
    }
}
