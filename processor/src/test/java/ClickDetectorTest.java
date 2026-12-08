import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ClickDetector}: construction, first-frame initialisation and tracking.
 *
 * We use a small synthetic image with a coloured square so that the CSRT tracker has texture to
 * work with. Because CSRT is an approximation, we only assert structure (one detection, label,
 * centroid range) rather than exact pixel positions.
 */
public class ClickDetectorTest {

    /** Creates a 200×200 grey image with a 40×40 red square at (80, 80). */
    private static BufferedImage redSquareImage() {
        BufferedImage img = new BufferedImage(200, 200, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.GRAY);
        g.fillRect(0, 0, 200, 200);
        g.setColor(Color.RED);
        g.fillRect(80, 80, 40, 40);
        g.dispose();
        return img;
    }

    // The detector can be constructed and closed without touching any video frames
    @Test
    void constructor_andClose_doNotThrow() {
        ClickDetector d = new ClickDetector(new Box(80, 80, 40, 40));
        d.close();
    }

    // On the first frame the detector initialises the tracker and returns the initial box
    @Test
    void firstFrame_returnsInitialBox() {
        Box initialBox = new Box(80, 80, 40, 40);
        try (ClickDetector d = new ClickDetector(initialBox)) {
            List<Detection> detections = d.detect(redSquareImage());

            assertFalse(detections.isEmpty(), "expected a detection on the first frame");
            Detection det = detections.get(0);
            assertEquals("target", det.label());
            assertEquals(initialBox, det.box());
            // centroid is centre of the box
            assertEquals(100, det.centroid().x());
            assertEquals(100, det.centroid().y());
        }
    }

    // On subsequent frames the tracker updates and returns a detection near the initial position
    @Test
    void secondFrame_returnsUpdatedBox() {
        try (ClickDetector d = new ClickDetector(new Box(80, 80, 40, 40))) {
            BufferedImage frame = redSquareImage();
            d.detect(frame); // initialise on first frame

            List<Detection> second = d.detect(frame); // same frame; tracker should still find it

            assertFalse(second.isEmpty(), "expected a detection on the second frame");
            Detection det = second.get(0);
            assertNotNull(det.centroid());
            // centroid should be close to the red square (within 30 px tolerance for CSRT)
            assertEquals(100, det.centroid().x(), 30.0);
            assertEquals(100, det.centroid().y(), 30.0);
        }
    }
}
