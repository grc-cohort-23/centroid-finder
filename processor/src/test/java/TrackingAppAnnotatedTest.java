import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The {@code --annotated} flag of {@link TrackingApp}, on the fixture video
 * {@code processor/sampleInput/ball.mp4} (2 seconds, 10 fps, 160x120, a red 20x20 square whose box in
 * frame n is (20 + 4n, 50, 20, 20); see {@link TrackingAppEndToEndTest}). The color mode needs no
 * OpenCV, so these tests run anywhere the processor builds.
 */
public class TrackingAppAnnotatedTest {

    private static String[] flags(Path dir, String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
                "--output", dir.resolve("out.tracks.csv").toString(),
                "--summary", dir.resolve("out.summary.json").toString(),
                "--mode", "color", "--color", "FF0000", "--threshold", "100"));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    // With --annotated the video exists, has one frame per sampled frame, and the summary names it
    @Test
    void run_withAnnotated_writesTheVideoAndNamesItInTheSummary(@TempDir Path dir) throws Exception {
        Path video = dir.resolve("out.annotated.mp4");

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir, "--annotated", video.toString())));

        assertTrue(Files.exists(video));
        String summary = Files.readString(dir.resolve("out.summary.json"));
        assertTrue(summary.contains("\"annotated_video\": \"out.annotated.mp4\""), summary);

        List<BufferedImage> frames = new ArrayList<>();
        try (FfmpegVideoFrameGrabber grabber = new FfmpegVideoFrameGrabber(video.toString())) {
            while (grabber.hasNext()) {
                frames.add(copyOf(grabber.nextFrame().frame()));
            }
        }
        assertEquals(20, frames.size(), "every frame is sampled at 10 fps");
        assertEquals(160, frames.get(0).getWidth());
        assertEquals(120, frames.get(0).getHeight());
        // Frame 5: the square's box is (40, 50, 20, 20) and its label sits just above it, over what is
        // black in the original video, so some pixel there is now bright.
        assertTrue(brightnessAround(frames.get(5), 44, 32, 70, 48) > 100, "the label should be drawn above the box");
        // ...and in frame 0 the same spot is still black, so the picture really changes from frame to frame.
        assertTrue(brightnessAround(frames.get(0), 100, 32, 130, 48) < 30, "frame 0 has no label that far right");
    }

    // Without --annotated nothing changes: no video, and the summary still says null
    @Test
    void run_withoutAnnotated_writesNoVideoAndTheSummaryIsNull(@TempDir Path dir) throws Exception {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        assertTrue(Files.readString(dir.resolve("out.summary.json")).contains("\"annotated_video\": null"));
        try (var files = Files.list(dir)) {
            assertEquals(List.of("out.summary.json", "out.tracks.csv"),
                    files.map(p -> p.getFileName().toString()).sorted().toList());
        }
    }

    // A path that cannot be written is the "output write failed" exit code
    @Test
    void run_withAnUnwritableAnnotatedPath_exitsWithTheWriteFailedCode(@TempDir Path dir) {
        String unwritable = dir.resolve("missing-folder").resolve("out.annotated.mp4").toString();

        assertEquals(VideoSummaryApp.EXIT_CSV_WRITE_FAILED, TrackingApp.run(flags(dir, "--annotated", unwritable)));
    }

    // The flag is read by the parser, in any mode, and is optional
    @Test
    void parser_readsAnnotatedAndDefaultsToNull() throws Exception {
        String[] base = {"--input", "in.mp4", "--output", "o.csv", "--summary", "s.json", "--mode", "motion"};

        assertNull(ArgumentParser.parseTrackingArguments(base).annotatedVideoPath());

        String[] withFlag = java.util.Arrays.copyOf(base, base.length + 2);
        withFlag[base.length] = "--annotated";
        withFlag[base.length + 1] = "a.mp4";
        assertEquals("a.mp4", ArgumentParser.parseTrackingArguments(withFlag).annotatedVideoPath());
    }

    // The summary JSON quotes the name, and null stays null
    @Test
    void summaryJson_namesTheAnnotatedVideoOrNull() {
        TrackingResult empty = new TrackingResult(List.of(), 0, 0, 0.0);

        assertTrue(SummaryJsonWriter.toJson("color", "{}", 10.0, empty, "a\"b.mp4").contains("\"annotated_video\": \"a\\\"b.mp4\""));
        assertTrue(SummaryJsonWriter.toJson("color", "{}", 10.0, empty, null).contains("\"annotated_video\": null"));
        assertFalse(SummaryJsonWriter.toJson("color", "{}", 10.0, empty).contains("\"annotated_video\": \""));
    }

    /** A copy of a decoded frame: the grabber reuses one image for every frame it hands out. */
    private static BufferedImage copyOf(BufferedImage frame) {
        BufferedImage copy = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
        copy.getGraphics().drawImage(frame, 0, 0, null);
        return copy;
    }

    /** The brightest pixel (average of the three channels) in the rectangle, inclusive. */
    private static int brightnessAround(BufferedImage image, int x0, int y0, int x1, int y1) {
        int best = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = image.getRGB(x, y);
                int average = (((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF)) / 3;
                best = Math.max(best, average);
            }
        }
        return best;
    }
}
