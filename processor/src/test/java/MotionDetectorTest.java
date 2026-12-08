import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MotionDetector} on small made-up frames: a black background with a white square
 * drawn where the test wants something to move. No video file is needed.
 */
public class MotionDetectorTest {
    private static final int WIDTH = 160;
    private static final int HEIGHT = 120;

    /** A black frame, with a white square of the given size at (x, y) when size is above zero. */
    private static BufferedImage frame(int x, int y, int size) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, WIDTH, HEIGHT);
        if (size > 0) {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(x, y, size, size);
        }
        graphics.dispose();
        return image;
    }

    /** Feeds a still background for a while so the detector has learned it. */
    private static MotionDetector learnedOnBlack() {
        MotionDetector detector = new MotionDetector();
        for (int i = 0; i < 10; i++) {
            detector.detect(frame(0, 0, 0));
        }
        return detector;
    }

    // Nothing moves in a still scene, so nothing is reported
    @Test
    void stillScene_reportsNoMotion() {
        MotionDetector detector = new MotionDetector();

        for (int i = 0; i < 5; i++) {
            assertTrue(detector.detect(frame(0, 0, 0)).isEmpty(), "frame " + i);
        }
    }

    // A square that appears after the background was learned is reported with a tight box around it
    @Test
    void squareAppears_isReportedWithItsBox() {
        MotionDetector detector = learnedOnBlack();

        List<Detection> detections = detector.detect(frame(60, 40, 24));

        assertEquals(1, detections.size());
        Detection square = detections.get(0);
        assertEquals("motion", square.label());
        assertEquals(1.0, square.confidence());
        Box box = square.box();
        assertTrue(Math.abs(box.x() - 60) <= 2 && Math.abs(box.y() - 40) <= 2, "box position " + box);
        assertTrue(Math.abs(box.width() - 24) <= 3 && Math.abs(box.height() - 24) <= 3, "box size " + box);
        assertTrue(Math.abs(square.centroid().x() - 72) <= 3 && Math.abs(square.centroid().y() - 52) <= 3,
                "center " + square.centroid());
    }

    // A speck smaller than the noise limit is ignored
    @Test
    void tinySpeck_isIgnored() {
        MotionDetector detector = learnedOnBlack();

        assertTrue(detector.detect(frame(80, 60, 2)).isEmpty());
    }

    // Two squares far apart are two detections, the larger one first
    @Test
    void twoSquares_areTwoDetectionsLargestFirst() {
        MotionDetector detector = learnedOnBlack();
        BufferedImage both = frame(10, 10, 12);
        Graphics2D graphics = both.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(110, 70, 30, 30);
        graphics.dispose();

        List<Detection> detections = detector.detect(both);

        assertEquals(2, detections.size());
        assertTrue(detections.get(0).size() > detections.get(1).size());
        assertTrue(detections.get(0).box().x() > 100, "the larger square is on the right: " + detections.get(0).box());
    }

    // The strips a moving square leaves in front of and behind it are joined into one detection
    @Test
    void movingSquare_isOneDetectionNotTwoStrips() {
        MotionDetector detector = learnedOnBlack();
        detector.detect(frame(40, 50, 20));

        List<Detection> detections = detector.detect(frame(60, 50, 20));

        assertEquals(1, detections.size(), detections.toString());
    }
}
