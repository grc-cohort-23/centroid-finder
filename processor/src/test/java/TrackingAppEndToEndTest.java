import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * End-to-end tests for {@link TrackingApp} on the fixture video {@code processor/sampleInput/ball.mp4}
 * (2 seconds, 10 fps, 160x120, a red 20x20 square at y = 50..69 whose left edge starts at x = 20 and
 * moves 4 pixels right per frame; see {@link VideoSummaryAppEndToEndTest}).
 *
 * At 10 frames per second every frame is sampled, so there are 20 rows, one per frame. The square's
 * left edge in frame n is 20 + 4n, so its centroid is x = 29 + 4n, y = 59, and its box is
 * (20 + 4n, 50, 20, 20).
 */
public class TrackingAppEndToEndTest {

    private static String[] flags(Path dir, String... extra) {
        String video = FfmpegVideoFrameGrabberTest.fixtureVideoPath();
        List<String> args = new java.util.ArrayList<>(List.of(
                "--input", video,
                "--output", dir.resolve("out.tracks.csv").toString(),
                "--summary", dir.resolve("out.summary.json").toString(),
                "--mode", "color", "--color", "FF0000", "--threshold", "100"));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    // The tracks CSV starts with the header from the format doc
    @Test
    void run_writesTheHeaderFirst(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        List<String> rows = Files.readAllLines(dir.resolve("out.tracks.csv"));

        assertEquals("timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h", rows.get(0));
    }

    // Every frame is sampled at 10 fps, and the square is found with its box and track id 1
    @Test
    void run_tenFps_oneRowPerFrameWithTheKnownBox(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        List<String> rows = Files.readAllLines(dir.resolve("out.tracks.csv"));

        assertEquals(21, rows.size(), "header plus 20 frames");
        assertEquals("0.00,0,1,target,1.00,29,59,20,50,20,20", rows.get(1));
        assertEquals("0.50,5,1,target,1.00,49,59,40,50,20,20", rows.get(6));
        assertEquals("1.90,19,1,target,1.00,105,59,96,50,20,20", rows.get(20));
    }

    // --fps 2 samples every 0.5 s, the same four moments the legacy app uses
    @Test
    void run_twoFps_matchesTheLegacyCentroids(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir, "--fps", "2")));

        List<String> rows = Files.readAllLines(dir.resolve("out.tracks.csv"));

        assertEquals(List.of(
                "0.00,0,1,target,1.00,29,59,20,50,20,20",
                "0.50,5,1,target,1.00,49,59,40,50,20,20",
                "1.00,10,1,target,1.00,69,59,60,50,20,20",
                "1.50,15,1,target,1.00,89,59,80,50,20,20"), rows.subList(1, rows.size()));
    }

    // The summary JSON reports the video size, the sampling and the one track
    @Test
    void run_writesTheSummaryJson(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir, "--fps", "2")));

        String json = Files.readString(dir.resolve("out.summary.json"));

        assertTrue(json.contains("\"version\": 1"), json);
        assertTrue(json.contains("\"mode\": \"color\""), json);
        assertTrue(json.contains("\"params\": { \"color\": \"FF0000\", \"threshold\": 100 }"), json);
        assertTrue(json.contains("\"video\": { \"width\": 160, \"height\": 120,"), json);
        assertTrue(json.contains("\"sampling\": { \"fps\": 2, \"frames_sampled\": 4 }"), json);
        assertTrue(json.contains("\"id\": 1, \"label\": \"target\", \"first_seen\": 0.00, \"last_seen\": 1.50, \"frames\": 4, \"avg_confidence\": 1.00"), json);
        assertTrue(json.contains("\"counts\": { \"target\": 1 }"), json);
    }

    // A color that is not in the video gives a header only, and a summary with no tracks
    @Test
    void run_colorNotInVideo_writesNoRows(@TempDir Path dir) throws IOException {
        String[] args = flags(dir);
        args[args.length - 3] = "00FF00";
        args[args.length - 1] = "50";

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(args));

        assertEquals(1, Files.readAllLines(dir.resolve("out.tracks.csv")).size());
        String json = Files.readString(dir.resolve("out.summary.json"));
        assertTrue(json.contains("\"tracks\": [],"), json);
        assertTrue(json.contains("\"counts\": {},"), json);
    }

    // A video that cannot be opened is exit code 4 and nothing is written
    @Test
    void run_missingVideo_returnsOpenFailed(@TempDir Path dir) {
        String[] args = flags(dir);
        args[1] = dir.resolve("nope.mp4").toString();

        assertEquals(VideoSummaryApp.EXIT_VIDEO_OPEN_FAILED, TrackingApp.run(args));
        assertFalse(Files.exists(dir.resolve("out.tracks.csv")));
    }

    // An output folder that does not exist is exit code 6
    @Test
    void run_unwritableOutput_returnsWriteFailed(@TempDir Path dir) {
        String[] args = flags(dir);
        args[3] = dir.resolve("missing-folder").resolve("out.tracks.csv").toString();

        assertEquals(VideoSummaryApp.EXIT_CSV_WRITE_FAILED, TrackingApp.run(args));
    }

    // Bad flags map to the same exit codes as the legacy app
    @Test
    void run_badArguments_returnsTheMatchingExitCodes(@TempDir Path dir) {
        assertEquals(VideoSummaryApp.EXIT_USAGE, TrackingApp.run(new String[] {}));
        assertEquals(VideoSummaryApp.EXIT_USAGE, TrackingApp.run(flags(dir, "--fps", "0")));
        assertEquals(VideoSummaryApp.EXIT_USAGE, TrackingApp.run(flags(dir, "--mode", "faces")));
        String[] badColor = flags(dir);
        badColor[badColor.length - 3] = "red";
        assertEquals(VideoSummaryApp.EXIT_BAD_COLOR, TrackingApp.run(badColor));
        String[] badThreshold = flags(dir);
        badThreshold[badThreshold.length - 1] = "x";
        assertEquals(VideoSummaryApp.EXIT_BAD_THRESHOLD, TrackingApp.run(badThreshold));
    }
}
