import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;

public class ColorDetectorTest {

    private final BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);

    // Fake image group finder: returns a preset list of groups, remembering the image it was given
    private static class StubImageGroupFinder implements ImageGroupFinder {
        private final List<Group> toReturn;
        BufferedImage lastImage;

        StubImageGroupFinder(List<Group> toReturn) {
            this.toReturn = toReturn;
        }

        @Override
        public List<Group> findConnectedGroups(BufferedImage image) {
            lastImage = image;
            return toReturn;
        }
    }

    // Every group becomes one detection, in the group finder's order (largest first)
    @Test
    void detect_turnsEachGroupIntoADetection() {
        StubImageGroupFinder finder = new StubImageGroupFinder(List.of(
                new Group(9, new Coordinate(4, 5)),
                new Group(2, new Coordinate(7, 8))));

        List<Detection> detections = new ColorDetector(finder).detect(image);

        assertEquals(List.of(
                new Detection("target", 1.0, new Coordinate(4, 5), 9),
                new Detection("target", 1.0, new Coordinate(7, 8), 2)), detections);
    }

    // The frame it was given is the frame the group finder sees
    @Test
    void detect_passesTheFrameToTheGroupFinder() {
        StubImageGroupFinder finder = new StubImageGroupFinder(List.of());

        new ColorDetector(finder).detect(image);

        assertEquals(image, finder.lastImage);
    }

    // No matching pixels means no detections, not a fake one at (-1, -1)
    @Test
    void detect_noGroups_returnsNoDetections() {
        List<Detection> detections = new ColorDetector(new StubImageGroupFinder(List.of())).detect(image);

        assertTrue(detections.isEmpty());
    }
}
