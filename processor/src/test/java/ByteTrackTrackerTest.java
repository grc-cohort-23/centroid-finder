import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

public class ByteTrackTrackerTest {

    private static Detection det(int x, int y, int w, int h, double conf) {
        Coordinate c = new Coordinate(x + w / 2, y + h / 2);
        return new Detection("obj", conf, c, w * h, new Box(x, y, w, h));
    }

    private static Detection highDet(int x, int y, int w, int h) {
        return det(x, y, w, h, 0.9);
    }

    private static Detection lowDet(int x, int y, int w, int h) {
        return det(x, y, w, h, 0.3);
    }

    // A single detection should start track id 1
    @Test
    void firstDetectionStartsTrackOne() {
        ByteTrackTracker tracker = new ByteTrackTracker();
        List<Track> tracks = tracker.update(0.0, List.of(highDet(10, 10, 50, 50)));
        assertEquals(1, tracks.size());
        assertEquals(1, tracks.get(0).id());
    }

    // Two non-overlapping detections get distinct ids
    @Test
    void twoDetectionsGetDistinctIds() {
        ByteTrackTracker tracker = new ByteTrackTracker();
        List<Track> tracks = tracker.update(0.0, List.of(
                highDet(0,   0, 30, 30),
                highDet(500, 0, 30, 30)));
        assertEquals(2, tracks.size());
        assertNotEquals(tracks.get(0).id(), tracks.get(1).id());
    }

    // A moving object keeps its id across frames when overlap is sufficient
    @Test
    void movingObjectKeepsId() {
        ByteTrackTracker tracker = new ByteTrackTracker();
        List<Track> first = tracker.update(0.0, List.of(highDet(100, 100, 60, 60)));
        int firstId = first.get(0).id();
        // move a small amount — boxes still overlap well
        List<Track> second = tracker.update(0.1, List.of(highDet(110, 105, 60, 60)));
        assertEquals(firstId, second.get(0).id());
    }

    // A low-confidence detection rescues a track that was missed in pass 1
    @Test
    void lowConfidenceDetectionResolvesUnmatchedTrack() {
        ByteTrackTracker tracker = new ByteTrackTracker();
        // frame 0: start one track with high confidence
        tracker.update(0.0, List.of(highDet(100, 100, 60, 60)));
        // frame 1: the same position but low confidence — pass 1 skips it, pass 2 recovers it
        List<Track> tracks = tracker.update(0.1, List.of(lowDet(100, 100, 60, 60)));
        assertEquals(1, tracks.size());
        assertEquals(1, tracks.get(0).id());
    }

    // A very low confidence detection that does not overlap any track is dropped (not a new track)
    @Test
    void unrecoverableLowConfDetectionIsDropped() {
        ByteTrackTracker tracker = new ByteTrackTracker();
        List<Track> tracks = tracker.update(0.0, List.of(lowDet(100, 100, 60, 60)));
        assertTrue(tracks.isEmpty());
    }

    // A track that disappears for more than maxMissedFrames is eventually purged
    @Test
    void disappearedTrackIsPurgedAfterMaxMissed() {
        ByteTrackTracker tracker = new ByteTrackTracker(0.6, 0.3, 0.2, 2);
        tracker.update(0.0, List.of(highDet(100, 100, 60, 60)));
        // skip a few frames with nothing
        tracker.update(0.1, List.of());
        tracker.update(0.2, List.of());
        tracker.update(0.3, List.of());
        // id 1 should be gone; a new detection gets id 2
        List<Track> tracks = tracker.update(0.4, List.of(highDet(100, 100, 60, 60)));
        assertEquals(1, tracks.size());
        assertNotEquals(1, tracks.get(0).id());
    }

    // A track that disappears and comes back within maxMissedFrames keeps its id
    @Test
    void trackThatReappearsWithinGraceKeepsId() {
        ByteTrackTracker tracker = new ByteTrackTracker(0.6, 0.3, 0.2, 5);
        List<Track> first = tracker.update(0.0, List.of(highDet(100, 100, 60, 60)));
        int originalId = first.get(0).id();
        // miss two frames
        tracker.update(0.1, List.of());
        tracker.update(0.2, List.of());
        // comes back
        List<Track> recovered = tracker.update(0.3, List.of(highDet(105, 105, 60, 60)));
        assertEquals(originalId, recovered.get(0).id());
    }

    // Multiple objects tracked simultaneously keep their own ids even when one disappears briefly
    @Test
    void twoObjectsTrackedIndependently() {
        ByteTrackTracker tracker = new ByteTrackTracker(0.6, 0.3, 0.2, 5);
        List<Track> f0 = tracker.update(0.0, List.of(
                highDet(50,  50,  40, 40),
                highDet(500, 500, 40, 40)));
        int id0 = f0.get(0).id();
        int id1 = f0.get(1).id();

        // object 0 disappears, object 1 moves slightly
        tracker.update(0.1, List.of(highDet(510, 510, 40, 40)));
        // both return
        List<Track> f2 = tracker.update(0.2, List.of(
                highDet(60,  60,  40, 40),
                highDet(515, 515, 40, 40)));
        // ids should match back to their originals
        assertEquals(id0, f2.stream().filter(t -> t.detection().box().x() < 200).findFirst().get().id());
        assertEquals(id1, f2.stream().filter(t -> t.detection().box().x() > 200).findFirst().get().id());
    }

    // Track ids are never reused once a track is purged
    @Test
    void trackIdsAreNeverReused() {
        ByteTrackTracker tracker = new ByteTrackTracker(0.6, 0.3, 0.2, 1);
        tracker.update(0.0, List.of(highDet(10, 10, 20, 20)));
        // let it expire
        tracker.update(0.1, List.of());
        tracker.update(0.2, List.of());
        // new detection
        List<Track> tracks = tracker.update(0.3, List.of(highDet(10, 10, 20, 20)));
        assertNotEquals(1, tracks.get(0).id());
    }
}
