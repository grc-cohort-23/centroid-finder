import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link TracksCsvWriter}, {@link SummaryJsonWriter}, the bounding box on {@link Group}
 * and the {@link FrameTracks} the sampler returns, using made-up detections so no video is needed.
 */
public class TracksOutputTest {

    private static Track track(int id, String label, double confidence, int x, int y, Box box) {
        return new Track(id, new Detection(label, confidence, new Coordinate(x, y), 10, box));
    }

    // Two cars and a person over three sampled frames; the middle frame has nothing in it
    private static TrackingResult sample() {
        return new TrackingResult(List.of(
                new FrameTracks(0, 0.0, List.of(
                        track(2, "person", 0.84, 120, 300, new Box(98, 240, 44, 120)),
                        track(1, "car", 0.91, 412, 288, new Box(360, 250, 104, 76)))),
                new FrameTracks(1, 0.1, List.of()),
                new FrameTracks(2, 0.2, List.of(
                        track(1, "car", 0.89, 418, 289, new Box(366, 251, 104, 76))))),
                1280, 720, 0.2);
    }

    // The header is first, rows are ordered by frame then track id, and empty frames have no rows
    @Test
    void csv_hasHeaderThenOneRowPerTrackPerFrame(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("t.csv");

        new TracksCsvWriter(file.toString()).write(sample());

        assertEquals(List.of(
                "timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h",
                "0.00,0,1,car,0.91,412,288,360,250,104,76",
                "0.00,0,2,person,0.84,120,300,98,240,44,120",
                "0.20,2,1,car,0.89,418,289,366,251,104,76"), Files.readAllLines(file));
    }

    // The format promises "\n" line endings on every platform
    @Test
    void csv_usesNewlineLineEndings(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("t.csv");

        new TracksCsvWriter(file.toString()).write(sample());

        assertTrue(!Files.readString(file).contains("\r"));
    }

    // The summary lists each track once, with its time on screen, and counts distinct tracks per label
    @Test
    void summary_listsTracksAndCountsPerLabel() {
        String json = SummaryJsonWriter.toJson("objects", "{ \"confidence\": 0.4 }", 10.0, sample());

        assertTrue(json.contains("\"version\": 1"), json);
        assertTrue(json.contains("\"mode\": \"objects\""), json);
        assertTrue(json.contains("\"params\": { \"confidence\": 0.4 }"), json);
        assertTrue(json.contains("\"video\": { \"width\": 1280, \"height\": 720, \"duration\": 0.20 }"), json);
        assertTrue(json.contains("\"sampling\": { \"fps\": 10, \"frames_sampled\": 3 }"), json);
        assertTrue(json.contains("{ \"id\": 1, \"label\": \"car\", \"first_seen\": 0.00, \"last_seen\": 0.20, \"frames\": 2, \"avg_confidence\": 0.90 }"), json);
        assertTrue(json.contains("{ \"id\": 2, \"label\": \"person\", \"first_seen\": 0.00, \"last_seen\": 0.00, \"frames\": 1, \"avg_confidence\": 0.84 }"), json);
        assertTrue(json.contains("\"counts\": { \"car\": 1, \"person\": 1 }"), json);
        assertTrue(json.contains("\"annotated_video\": null"), json);
    }

    // Characters JSON cares about are escaped in strings
    @Test
    void summary_escapesStrings() {
        assertEquals("\"a\\\"b\\\\c\\n\"", SummaryJsonWriter.quote("a\"b\\c\n"));
    }

    // The box is extra information: a group with a box equals the same group without one
    @Test
    void group_equalityIgnoresTheBox() {
        Group withBox = new Group(4, new Coordinate(2, 3), new Box(1, 2, 3, 3));
        Group withoutBox = new Group(4, new Coordinate(2, 3));

        assertEquals(withoutBox, withBox);
        assertEquals(withoutBox.hashCode(), withBox.hashCode());
    }

    // The real group finder reports the smallest rectangle holding the group's pixels
    @Test
    void dfsGroupFinder_reportsTheBoundingBox() {
        int[][] image = {
            {0, 0, 0, 0, 0},
            {0, 1, 1, 0, 0},
            {0, 0, 1, 0, 1},
            {0, 0, 1, 0, 0}};

        List<Group> groups = new DfsBinaryGroupFinder().findConnectedGroups(image);

        assertEquals(new Box(1, 1, 2, 3), groups.get(0).box());
        assertEquals(new Box(4, 2, 1, 1), groups.get(1).box());
    }

    // The sampler hands back every track, the frame index counts skipped frames too, and the
    // video's size and length come with it
    @Test
    void sampler_trackFrames_reportsIndexSizeAndDuration() {
        BufferedImage image = new BufferedImage(6, 4, BufferedImage.TYPE_INT_RGB);
        List<FrameData> frames = List.of(
                new FrameData(image, 0.0), new FrameData(image, 0.25), new FrameData(image, 0.5), new FrameData(image, 0.75));
        java.util.ArrayDeque<FrameData> queue = new java.util.ArrayDeque<>(frames);
        VideoFrameGrabber grabber = new VideoFrameGrabber() {
            @Override public boolean hasNext() { return !queue.isEmpty(); }
            @Override public FrameData nextFrame() { return queue.removeFirst(); }
            @Override public double peekTimestamp() { return queue.peekFirst().timestamp(); }
            @Override public void skipFrame() { queue.removeFirst(); }
        };
        Detector detector = frame -> List.of(new Detection("target", 1.0, new Coordinate(1, 1), 1));
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, detector, new SingleTargetTracker(), 0.5);

        TrackingResult result = finder.trackFrames();

        assertEquals(List.of(0, 2), result.frames().stream().map(FrameTracks::frameIndex).toList());
        assertEquals(6, result.width());
        assertEquals(4, result.height());
        assertEquals(0.75, result.duration());
    }
}
