import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;

public class SamplingVideoGroupFinderTest {

    // Fake grabber: hands out a preset sequence of frames, one per call to nextFrame()
    private static class StubGrabber implements VideoFrameGrabber {
        private final Deque<FrameData> frames;
        int nextFrameCalls = 0;

        StubGrabber(List<FrameData> frames) {
            this.frames = new ArrayDeque<>(frames);
        }

        @Override
        public boolean hasNext() {
            return !frames.isEmpty();
        }

        @Override
        public FrameData nextFrame() {
            nextFrameCalls++;
            return frames.removeFirst();
        }

        @Override
        public double peekTimestamp() {
            return frames.peekFirst().timestamp();
        }

        @Override
        public void skipFrame() {
            frames.removeFirst();
        }
    }

    // Fake image group finder: returns a preset list of groups for every frame it's given
    private static class StubImageGroupFinder implements ImageGroupFinder {
        private final List<Group> toReturn;
        int calls = 0;

        StubImageGroupFinder(List<Group> toReturn) {
            this.toReturn = toReturn;
        }

        @Override
        public List<Group> findConnectedGroups(BufferedImage image) {
            calls++;
            return toReturn;
        }
    }

    private final BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);

    // An empty video produces no results
    @Test
    void emptyVideo_returnsEmptyList() {
        StubGrabber grabber = new StubGrabber(List.of());
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(List.of());
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertTrue(results.isEmpty());
    }

    // A frame with a matching group reports that group's centroid
    @Test
    void frameWithGroup_reportsLargestCentroid() {
        List<Group> groups = List.of(new Group(4, new Coordinate(10, 20)));
        StubGrabber grabber = new StubGrabber(List.of(new FrameData(image, 0.0)));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(groups);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(new VideoResult(0.0, new Coordinate(10, 20))), results);
    }

    // A frame with no matching groups reports (-1,-1), not an exception
    @Test
    void frameWithNoGroups_reportsNegativeOneCoordinate() {
        StubGrabber grabber = new StubGrabber(List.of(new FrameData(image, 0.0)));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(List.of());
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(new VideoResult(0.0, new Coordinate(-1, -1))), results);
    }

    // Frames landing exactly on each interval are all sampled
    @Test
    void framesOnEveryInterval_areAllSampled() {
        List<Group> groups = List.of(new Group(1, new Coordinate(0, 0)));
        StubGrabber grabber = new StubGrabber(List.of(
            new FrameData(image, 0.0),
            new FrameData(image, 0.5),
            new FrameData(image, 1.0)
        ));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(groups);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(3, results.size());
        assertEquals(3, imageGroupFinder.calls);
    }

    // A frame that arrives before the next sampling target is skipped, not processed
    @Test
    void frameBeforeTarget_isSkipped() {
        List<Group> groups = List.of(new Group(1, new Coordinate(0, 0)));
        StubGrabber grabber = new StubGrabber(List.of(
            new FrameData(image, 0.0),
            new FrameData(image, 0.2),
            new FrameData(image, 0.6)
        ));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(groups);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(0.0, 0.6), results.stream().map(VideoResult::timestamp).toList());
    }

    // After a gap, one frame is processed and the target becomes its timestamp plus the interval,
    // so a frame 0.2 s later is skipped (3.2 < 3.5) instead of producing a second row
    @Test
    void gapBetweenTimestamps_producesOneRowNotABurst() {
        List<Group> groups = List.of(new Group(1, new Coordinate(0, 0)));
        StubGrabber grabber = new StubGrabber(List.of(
            new FrameData(image, 0.0),
            new FrameData(image, 3.0),
            new FrameData(image, 3.2),
            new FrameData(image, 3.5)
        ));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(groups);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(0.0, 3.0, 3.5), results.stream().map(VideoResult::timestamp).toList());
    }

    // No two sampled rows are ever closer together than the interval apart, whatever the gaps
    @Test
    void sampledRows_areNeverCloserThanTheInterval() {
        List<FrameData> frames = new java.util.ArrayList<>();
        double[] stamps = {0.0, 0.1, 0.45, 0.5, 2.9, 3.0, 3.1, 3.4, 3.6, 3.7, 9.0, 9.2};
        for (double t : stamps) {
            frames.add(new FrameData(image, t));
        }
        StubGrabber grabber = new StubGrabber(frames);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(
            grabber, new StubImageGroupFinder(List.of()), 0.5);

        List<VideoResult> results = finder.findCentroids();

        for (int i = 1; i < results.size(); i++) {
            double spacing = results.get(i).timestamp() - results.get(i - 1).timestamp();
            assertTrue(spacing >= 0.5 - 1e-9, "rows " + (i - 1) + " and " + i + " are " + spacing + " apart");
        }
    }

    // The next target counts from the frame that was sampled, not from the old target, so a frame
    // that arrives late shifts the later samples by its lateness
    @Test
    void lateFrame_shiftsTheNextTarget() {
        StubGrabber grabber = new StubGrabber(List.of(
            new FrameData(image, 0.0),
            new FrameData(image, 0.52),
            new FrameData(image, 1.0),
            new FrameData(image, 1.03)
        ));
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(
            grabber, new StubImageGroupFinder(List.of()), 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(0.0, 0.52, 1.03), results.stream().map(VideoResult::timestamp).toList());
    }

    // Frames that are not sampled are skipped, never converted by nextFrame()
    @Test
    void unsampledFrames_areSkippedWithoutConversion() {
        StubGrabber grabber = new StubGrabber(List.of(
            new FrameData(image, 0.0),
            new FrameData(image, 0.1),
            new FrameData(image, 0.2),
            new FrameData(image, 0.5)
        ));
        StubImageGroupFinder imageGroupFinder = new StubImageGroupFinder(List.of());
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, imageGroupFinder, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(2, results.size());
        assertEquals(2, grabber.nextFrameCalls);
    }

    // A custom detector and tracker are used instead of the color pipeline: the row comes from
    // the first track the tracker returns, and the tracker sees each sampled frame's timestamp
    @Test
    void customDetectorAndTracker_rowComesFromTheFirstTrack() {
        List<Double> timestampsSeen = new java.util.ArrayList<>();
        Detector detector = frame -> List.of(new Detection("face", 0.9, new Coordinate(1, 2), 5));
        Tracker tracker = (timestamp, detections) -> {
            timestampsSeen.add(timestamp);
            return List.of(new Track(7, new Detection("face", 0.9, new Coordinate(30, 40), 5)));
        };
        StubGrabber grabber = new StubGrabber(List.of(new FrameData(image, 0.0), new FrameData(image, 0.5)));
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(grabber, detector, tracker, 0.5);

        List<VideoResult> results = finder.findCentroids();

        assertEquals(List.of(
                new VideoResult(0.0, new Coordinate(30, 40)),
                new VideoResult(0.5, new Coordinate(30, 40))), results);
        assertEquals(List.of(0.0, 0.5), timestampsSeen);
    }

    // Frames exactly on schedule are all sampled even when the doubles are a hair off (0.1 + 0.1 is
    // not exactly 0.2 for every pair), so a 10 fps video sampled at 10 fps gives every frame
    @Test
    void framesOnSchedule_areAllSampledDespiteRoundingError() {
        List<FrameData> frames = new java.util.ArrayList<>();
        for (int n = 0; n < 20; n++) {
            frames.add(new FrameData(image, n / 10.0));
        }
        StubGrabber grabber = new StubGrabber(frames);
        SamplingVideoGroupFinder finder = new SamplingVideoGroupFinder(
                grabber, new StubImageGroupFinder(List.of(new Group(1, new Coordinate(0, 0)))), 1.0 / 10.0);

        assertEquals(20, finder.findCentroids().size());
    }
}
