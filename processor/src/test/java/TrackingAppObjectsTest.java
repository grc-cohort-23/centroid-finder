import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The objects mode on the command line: the flags {@code --mode objects --classes ... --confidence ...},
 * and a run of {@link TrackingApp}. Flag parsing and the "model is missing" exit code need no model;
 * the full run on {@code ball.mp4} needs the RF-DETR model file and skips itself without it and on
 * Windows (see {@link OnnxObjectDetectorTest} for why).
 */
public class TrackingAppObjectsTest {

    private static final String[] BASE = {
        "--input", "in.mp4", "--output", "o.tracks.csv", "--summary", "o.summary.json", "--mode", "objects"};

    private static String[] withFlags(String... extra) {
        List<String> args = new ArrayList<>(List.of(BASE));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    private static ArgumentParser.Problem problemFor(String... args) {
        return assertThrows(ArgumentParser.ArgumentException.class,
                () -> ArgumentParser.parseTrackingArguments(args)).getProblem();
    }

    // ---- flags ----

    @Test
    void objectsMode_needsNoOtherFlagsAndDefaultsToEveryClass() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(withFlags());

        assertEquals("objects", arguments.mode());
        assertNull(arguments.classIds(), "no --classes means every class");
        assertEquals(ArgumentParser.DEFAULT_OBJECT_CONFIDENCE, arguments.confidence());
    }

    @Test
    void objectsMode_readsClassNamesAndConfidence() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(
                withFlags("--classes", "Person, traffic_light,car", "--confidence", "0.55"));

        assertEquals(Set.of(1, 10, 3), arguments.classIds());
        assertEquals(0.55, arguments.confidence());
    }

    @Test
    void objectsMode_rejectsAnUnknownClassAnEmptyListAndABadConfidence() {
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(withFlags("--classes", "person,unicorn")));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(withFlags("--classes", " , ")));
        for (String bad : new String[] {"0", "-0.1", "1.5", "high", "NaN"}) {
            assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(withFlags("--confidence", bad)), bad);
        }
    }

    @Test
    void objectsMode_rejectsFlagsOfOtherModes() {
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(withFlags("--color", "FF0000")));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(withFlags("--box", "1,2,3,4")));
    }

    @Test
    void otherModes_rejectTheObjectsFlags() {
        for (String mode : new String[] {"motion", "faces"}) {
            assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor("--input", "i", "--output", "o", "--summary", "s",
                    "--mode", mode, "--classes", "person"), mode);
        }
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor("--input", "i", "--output", "o", "--summary", "s",
                "--color", "FF0000", "--threshold", "10", "--confidence", "0.5"));
    }

    // ---- running ----

    // A model that is not there is the "model failed" exit code, with a hint about the download script
    @Test
    void run_withAMissingModelExitsWithTheModelFailedCode(@TempDir Path dir) {
        String[] args = {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("o.tracks.csv").toString(),
            "--summary", dir.resolve("o.summary.json").toString(),
            "--mode", "objects"};

        int exit = TrackingApp.run(args, arguments -> new TrackingApp.Setup(
                new OnnxObjectDetector(dir.resolve("missing.onnx"), null, 0.4f), "{}"));

        assertEquals(TrackingApp.EXIT_MODEL_FAILED, exit);
        assertTrue(Files.notExists(dir.resolve("o.tracks.csv")), "no output is written when the model cannot load");
    }

    // The whole pipeline on the fixture video: the summary says objects and names the settings used
    @Test
    void run_onTheFixtureVideoWritesTheTracksAndSummary(@TempDir Path dir) throws Exception {
        assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"),
                "ONNX Runtime crashes the JVM next to the JDK's old msvcp140.dll on Windows");
        assumeTrue(Files.isRegularFile(OnnxObjectDetector.defaultModelPath()),
                "RF-DETR model not downloaded (processor/scripts/download-models.sh)");
        String[] args = {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("o.tracks.csv").toString(),
            "--summary", dir.resolve("o.summary.json").toString(),
            "--mode", "objects", "--classes", "person,car", "--confidence", "0.5", "--fps", "2"};

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(args));

        List<String> rows = Files.readAllLines(dir.resolve("o.tracks.csv"));
        assertEquals("timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h", rows.get(0));
        String summary = Files.readString(dir.resolve("o.summary.json"));
        assertTrue(summary.contains("\"mode\": \"objects\""), summary);
        assertTrue(summary.contains("\"classes\": [\"person\", \"car\"]"), summary);
        assertTrue(summary.contains("\"confidence\": 0.5"), summary);
    }
}
