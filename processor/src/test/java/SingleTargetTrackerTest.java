import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

public class SingleTargetTrackerTest {

    private static Detection detection(int x, int y, int size) {
        return new Detection("target", 1.0, new Coordinate(x, y), size);
    }

    // The first (strongest) detection is the target; the rest are ignored
    @Test
    void update_followsTheFirstDetection() {
        Detection largest = detection(4, 5, 9);

        List<Track> tracks = new SingleTargetTracker().update(0.0, List.of(largest, detection(7, 8, 2)));

        assertEquals(List.of(new Track(1, largest)), tracks);
    }

    // A frame with nothing detected has no track
    @Test
    void update_noDetections_returnsNoTracks() {
        assertTrue(new SingleTargetTracker().update(0.5, List.of()).isEmpty());
    }

    // The target keeps id 1 on every frame, wherever it moves
    @Test
    void update_keepsTheSameIdAcrossFrames() {
        SingleTargetTracker tracker = new SingleTargetTracker();

        Track first = tracker.update(0.0, List.of(detection(1, 1, 4))).get(0);
        Track second = tracker.update(0.5, List.of(detection(30, 40, 4))).get(0);

        assertEquals(first.id(), second.id());
        assertEquals(1, second.id());
    }
}
