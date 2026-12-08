import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link IouTracker} and {@link Box#iou(Box)}, using made-up boxes so no video is needed.
 */
public class IouTrackerTest {

    private static Detection at(int x, int y, int w, int h) {
        Box box = new Box(x, y, w, h);
        return new Detection("motion", 1.0, new Coordinate(x + w / 2, y + h / 2), w * h, box);
    }

    // ---- Box.iou ----

    // The same box overlaps itself completely, and boxes that do not touch do not overlap at all
    @Test
    void iou_sameBoxIsOne_farBoxIsZero() {
        Box box = new Box(10, 10, 20, 20);

        assertEquals(1.0, box.iou(box));
        assertEquals(0.0, box.iou(new Box(100, 100, 20, 20)));
    }

    // Boxes that only share an edge have no area in common
    @Test
    void iou_touchingEdgesIsZero() {
        assertEquals(0.0, new Box(0, 0, 10, 10).iou(new Box(10, 0, 10, 10)));
    }

    // Half of each box overlapping gives 1/3: the shared 50 pixels over the 150 they cover together
    @Test
    void iou_halfOverlap() {
        assertEquals(1.0 / 3.0, new Box(0, 0, 10, 10).iou(new Box(5, 0, 10, 10)), 1e-9);
    }

    // ---- IouTracker ----

    // The first detection starts track 1, and a slightly moved box in the next frame keeps that id
    @Test
    void sameObjectMovingSlightly_keepsItsId() {
        IouTracker tracker = new IouTracker();

        Track first = tracker.update(0.0, List.of(at(10, 10, 20, 20))).get(0);
        Track second = tracker.update(0.1, List.of(at(14, 10, 20, 20))).get(0);

        assertEquals(1, first.id());
        assertEquals(1, second.id());
    }

    // Two objects far apart get different ids, and each keeps its own across frames
    @Test
    void twoObjects_getTwoIdsAndKeepThem() {
        IouTracker tracker = new IouTracker();

        List<Track> first = tracker.update(0.0, List.of(at(10, 10, 20, 20), at(100, 100, 20, 20)));
        List<Track> second = tracker.update(0.1, List.of(at(102, 100, 20, 20), at(12, 10, 20, 20)));

        assertEquals(List.of(1, 2), first.stream().map(Track::id).toList());
        // The detections came in the other order this time, but each matched its own object
        assertEquals(List.of(2, 1), second.stream().map(Track::id).toList());
    }

    // A box that jumps far away is a new object, not the old one
    @Test
    void farJump_startsANewTrack() {
        IouTracker tracker = new IouTracker();

        tracker.update(0.0, List.of(at(10, 10, 20, 20)));
        Track jumped = tracker.update(0.1, List.of(at(100, 80, 20, 20))).get(0);

        assertEquals(2, jumped.id());
    }

    // An object missed for a few frames gets its id back when it reappears nearby
    @Test
    void missedBriefly_keepsTheIdWhenItReturns() {
        IouTracker tracker = new IouTracker();
        tracker.update(0.0, List.of(at(10, 10, 20, 20)));

        assertTrue(tracker.update(0.1, List.of()).isEmpty());
        assertTrue(tracker.update(0.2, List.of()).isEmpty());
        Track back = tracker.update(0.3, List.of(at(11, 10, 20, 20))).get(0);

        assertEquals(1, back.id());
    }

    // Past the patience limit the track is forgotten, and its id is never handed out again
    @Test
    void missedTooLong_isForgottenAndTheIdIsNotReused() {
        IouTracker tracker = new IouTracker(0.3, 2);
        tracker.update(0.0, List.of(at(10, 10, 20, 20)));
        for (int i = 1; i <= 3; i++) {
            tracker.update(i * 0.1, List.of());
        }

        Track later = tracker.update(0.4, List.of(at(10, 10, 20, 20))).get(0);

        assertNotEquals(1, later.id());
        assertEquals(2, later.id());
    }

    // Two detections cannot both continue the same track: the better overlap wins, the other is new
    @Test
    void twoDetectionsNearOneTrack_onlyTheBetterMatchContinuesIt() {
        IouTracker tracker = new IouTracker();
        tracker.update(0.0, List.of(at(10, 10, 20, 20)));

        List<Track> tracks = tracker.update(0.1, List.of(at(16, 10, 20, 20), at(11, 10, 20, 20)));

        assertEquals(List.of(2, 1), tracks.stream().map(Track::id).toList());
    }

    // No detections at all is fine on the very first frame too
    @Test
    void noDetections_returnsNoTracks() {
        assertTrue(new IouTracker().update(0.0, List.of()).isEmpty());
    }

    // A thin strip that moves farther than it is wide does not overlap its old self, but it is still
    // the same object: its center is close compared with its size
    @Test
    void thinStripMovingPastItsOwnWidth_keepsItsId() {
        IouTracker tracker = new IouTracker();

        Track first = tracker.update(0.0, List.of(at(40, 50, 4, 20))).get(0);
        Track second = tracker.update(0.1, List.of(at(48, 50, 4, 20))).get(0);

        assertEquals(1, first.id());
        assertEquals(1, second.id());
    }

    // Close in distance is not enough when the box is small and the jump is big
    @Test
    void jumpMuchBiggerThanTheBox_isANewTrack() {
        IouTracker tracker = new IouTracker();

        tracker.update(0.0, List.of(at(40, 50, 4, 20)));
        Track jumped = tracker.update(0.1, List.of(at(100, 50, 4, 20))).get(0);

        assertEquals(2, jumped.id());
    }
}
