import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for the faces mode of {@link TrackingApp}. The YuNet model is downloaded by
 * {@code processor/scripts/download-models.sh}, so the tests that need it are skipped without it.
 * The fixture video {@code ball.mp4} (a red square on black) has no faces, which is what these tests
 * rely on: a real face needs a photo of a person, and the repository does not carry those.
 */
public class TrackingAppFacesTest {
    private static final Path MODEL = Path.of("models", YuNetFaceDetector.MODEL_FILE);

    private static String[] flags(Path dir, String... extra) {
        List<String> args = new java.util.ArrayList<>(List.of(
                "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
                "--output", dir.resolve("out.tracks.csv").toString(),
                "--summary", dir.resolve("out.summary.json").toString(),
                "--mode", "faces"));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    // With the model in place, a video with no faces gives a header-only CSV and an empty summary
    @Test
    void run_facesOnBall_findsNoFaces(@TempDir Path dir) throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(MODEL), "model not downloaded");

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(flags(dir), MODEL));

        assertEquals(1, Files.readAllLines(dir.resolve("out.tracks.csv")).size());
        String json = Files.readString(dir.resolve("out.summary.json"));
        assertTrue(json.contains("\"mode\": \"faces\""), json);
        assertTrue(json.contains("\"tracks\": [],"), json);
        assertTrue(json.contains("\"counts\": {},"), json);
    }

    // A missing model is exit code 7 and nothing is written
    @Test
    void run_facesWithoutModel_returnsModelFailed(@TempDir Path dir) {
        int exit = TrackingApp.run(flags(dir), dir.resolve("missing.onnx"));

        assertEquals(TrackingApp.EXIT_MODEL_FAILED, exit);
        assertTrue(!Files.exists(dir.resolve("out.tracks.csv")));
    }

    // Faces takes no settings, and refuses flags meant for other modes
    @Test
    void parse_facesTakesNoModeSettings() throws ArgumentParser.ArgumentException {
        String[] base = {"--input", "i", "--output", "o", "--summary", "s", "--mode", "faces"};

        assertEquals("faces", ArgumentParser.parseTrackingArguments(base).mode());
        for (String[] extra : new String[][] {{"--color", "FF0000"}, {"--threshold", "5"}, {"--box", "1,2,3,4"}}) {
            String[] withExtra = java.util.stream.Stream.concat(java.util.Arrays.stream(base), java.util.Arrays.stream(extra)).toArray(String[]::new);
            ArgumentParser.ArgumentException e = assertThrows(ArgumentParser.ArgumentException.class,
                    () -> ArgumentParser.parseTrackingArguments(withExtra));
            assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem());
        }
    }
}
