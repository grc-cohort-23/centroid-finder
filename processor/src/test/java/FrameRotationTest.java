import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link FrameRotation}: the angle-to-quarter-turn conversion and the pixel moves.
 * The image used is 3 wide and 2 tall with a different color in every pixel, so a wrong turn
 * direction or a mixed-up axis shows up as a wrong pixel.
 */
public class FrameRotationTest {

    /** Pixel (x, y) is 0xRRGGBB with red = x and green = y, so every pixel is unique. */
    private static BufferedImage threeByTwo() {
        BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 3; x++) {
                image.setRGB(x, y, colorAt(x, y));
            }
        }
        return image;
    }

    private static int colorAt(int x, int y) {
        return (x << 16) | (y << 8);
    }

    @Test
    void quarterTurnsFollowsTheCounterClockwiseConvention() {
        assertEquals(0, FrameRotation.quarterTurns(0));
        assertEquals(1, FrameRotation.quarterTurns(90));
        assertEquals(2, FrameRotation.quarterTurns(180));
        assertEquals(3, FrameRotation.quarterTurns(270));
        // An iPhone portrait clip reports -90: one clockwise turn, which is three counter-clockwise.
        assertEquals(3, FrameRotation.quarterTurns(-90));
        assertEquals(1, FrameRotation.quarterTurns(-270));
        assertEquals(0, FrameRotation.quarterTurns(360));
    }

    @Test
    void quarterTurnsRoundsOddAnglesAndIgnoresNonNumbers() {
        assertEquals(1, FrameRotation.quarterTurns(89.4));
        assertEquals(3, FrameRotation.quarterTurns(-91));
        assertEquals(0, FrameRotation.quarterTurns(Double.NaN));
        assertEquals(0, FrameRotation.quarterTurns(Double.POSITIVE_INFINITY));
    }

    @Test
    void zeroTurnsReturnsTheSameImage() {
        BufferedImage image = threeByTwo();
        assertSame(image, FrameRotation.rotate(image, 0));
        assertSame(image, FrameRotation.rotate(image, 4));
    }

    @Test
    void oneCounterClockwiseTurnSwapsSidesAndMovesPixelsLeftToTop() {
        BufferedImage rotated = FrameRotation.rotate(threeByTwo(), 1);

        assertEquals(2, rotated.getWidth());
        assertEquals(3, rotated.getHeight());
        // The top-left pixel (0,0) ends up bottom-left, the top-right (2,0) top-left.
        assertEquals(colorAt(0, 0) & 0xFFFFFF, rotated.getRGB(0, 2) & 0xFFFFFF);
        assertEquals(colorAt(2, 0) & 0xFFFFFF, rotated.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(colorAt(2, 1) & 0xFFFFFF, rotated.getRGB(1, 0) & 0xFFFFFF);
    }

    @Test
    void twoTurnsKeepTheSizeAndFlipBothAxes() {
        BufferedImage rotated = FrameRotation.rotate(threeByTwo(), 2);

        assertEquals(3, rotated.getWidth());
        assertEquals(2, rotated.getHeight());
        assertEquals(colorAt(0, 0) & 0xFFFFFF, rotated.getRGB(2, 1) & 0xFFFFFF);
        assertEquals(colorAt(2, 1) & 0xFFFFFF, rotated.getRGB(0, 0) & 0xFFFFFF);
    }

    @Test
    void threeTurnsIsOneClockwiseTurn() {
        BufferedImage rotated = FrameRotation.rotate(threeByTwo(), 3);

        assertEquals(2, rotated.getWidth());
        assertEquals(3, rotated.getHeight());
        // Clockwise: the top-left pixel (0,0) ends up top-right, the bottom-left (0,1) top-left.
        assertEquals(colorAt(0, 0) & 0xFFFFFF, rotated.getRGB(1, 0) & 0xFFFFFF);
        assertEquals(colorAt(0, 1) & 0xFFFFFF, rotated.getRGB(0, 0) & 0xFFFFFF);
    }

    @Test
    void fourTurnsInARowGiveBackTheOriginalPixels() {
        BufferedImage image = threeByTwo();
        BufferedImage turned = image;
        for (int i = 0; i < 4; i++) {
            turned = FrameRotation.rotate(turned, 1);
        }
        assertEquals(image.getWidth(), turned.getWidth());
        assertEquals(image.getHeight(), turned.getHeight());
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                assertEquals(image.getRGB(x, y), turned.getRGB(x, y));
            }
        }
    }
}
