import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for the motion mode of {@link TrackingApp} and the flag rules for it, on the fixture video
 * {@code processor/sampleInput/ball.mp4} (a red 20x20 square on black, moving 4 pixels right per
 * frame at y = 50..69, starting at x = 20).
 *
 * A background subtractor only sees the edges of an object that moves this slowly and cleanly, so
 * the motion shows up as thin strips along the square's edges rather than the whole square. The
 * assertions check what must hold for any sensible result, not exact pixels.
 */
public class TrackingAppMotionTest {

    private static String[] flags(Path dir, String... extra) {
        List<String> args = new java.util.ArrayList<>(List.of(
                "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
                "--output", dir.resolve("out.tracks.csv").toString(),
                "--summary", dir.resolve("out.summary.json").toString(),
                "--mode", "motion"));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    // The motion rows have the right label, sit on the square's row of pixels, and move right with it
    @Test
    void run_motionOnBall_reportsTheSquareMovingRight(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        List<String> lines = Files.readAllLines(dir.resolve("out.tracks.csv"));
        List<String> rows = lines.subList(1, lines.size());

        assertTrue(rows.size() >= 15, "expected a row for most frames, got " + rows.size());
        int lastX = -1;
        for (String row : rows) {
            String[] columns = row.split(",");
            assertEquals("motion", columns[3]);
            int y = Integer.parseInt(columns[6]);
            assertTrue(y >= 50 && y <= 69, "y " + y + " is not on the square: " + row);
            int boxHeight = Integer.parseInt(columns[10]);
            assertTrue(boxHeight >= 18 && boxHeight <= 24, "box height " + boxHeight + ": " + row);
            lastX = Math.max(lastX, Integer.parseInt(columns[5]));
        }
        assertTrue(lastX > 100, "the square ends near x = 110, the right-most row was at " + lastX);
    }

    // The first frame is only used to learn the background, so it has no rows
    @Test
    void run_motionOnBall_firstFrameHasNoRows(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        List<String> lines = Files.readAllLines(dir.resolve("out.tracks.csv"));

        assertTrue(lines.stream().skip(1).noneMatch(line -> line.split(",")[1].equals("0")), "frame 0 should have no rows");
    }

    // One object moving along a line keeps one id (plus at most a trailing edge), not a new id per frame
    @Test
    void run_motionOnBall_doesNotMakeANewTrackEveryFrame(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        Set<String> ids = Files.readAllLines(dir.resolve("out.tracks.csv")).stream()
                .skip(1).map(line -> line.split(",")[2]).collect(Collectors.toSet());

        assertTrue(ids.size() <= 3, "track ids: " + ids);
    }

    // The summary reports the motion mode with no parameters
    @Test
    void run_motionOnBall_summaryNamesTheMode(@TempDir Path dir) throws IOException {
        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir)));

        String json = Files.readString(dir.resolve("out.summary.json"));

        assertTrue(json.contains("\"mode\": \"motion\""), json);
        assertTrue(json.contains("\"params\": {}"), json);
        assertTrue(json.contains("\"video\": { \"width\": 160, \"height\": 120,"), json);
    }

    // Motion needs no color, threshold or box, and refuses them rather than ignoring them
    @Test
    void parse_motionTakesNoModeSettings() throws ArgumentParser.ArgumentException {
        String[] base = {"--input", "i", "--output", "o", "--summary", "s", "--mode", "motion"};

        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(base);

        assertEquals("motion", arguments.mode());
        for (String[] extra : new String[][] {{"--color", "FF0000"}, {"--threshold", "5"}, {"--box", "1,2,3,4"}}) {
            String[] withExtra = java.util.stream.Stream.concat(java.util.Arrays.stream(base), java.util.Arrays.stream(extra)).toArray(String[]::new);
            ArgumentParser.ArgumentException e = assertThrows(ArgumentParser.ArgumentException.class,
                    () -> ArgumentParser.parseTrackingArguments(withExtra));
            assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem());
        }
    }
}
