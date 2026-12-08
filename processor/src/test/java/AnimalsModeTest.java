import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The animals mode: the objects mode with a fixed list of the ten COCO animals. Parsing and the class
 * filter need no model; the full run on {@code ball.mp4} needs the RF-DETR model file and skips itself
 * without it and on Windows (see {@link OnnxObjectDetectorTest} for why).
 */
public class AnimalsModeTest {

    private static final String[] BASE = {
        "--input", "in.mp4", "--output", "o.tracks.csv", "--summary", "o.summary.json", "--mode", "animals"};

    private static String[] withFlags(String... extra) {
        List<String> args = new ArrayList<>(List.of(BASE));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    private static ArgumentParser.ArgumentException refusal(String... args) {
        return assertThrows(ArgumentParser.ArgumentException.class, () -> ArgumentParser.parseTrackingArguments(args));
    }

    // ---- the preset ----

    @Test
    void theAnimalPresetIsTheTenCocoAnimals() {
        List<String> names = CocoClasses.ANIMALS.stream().map(CocoClasses::nameOf).toList();

        assertEquals(List.of("bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe"), names);
    }

    @Test
    void theAnimalPresetCannotBeChanged() {
        assertThrows(UnsupportedOperationException.class, () -> CocoClasses.ANIMALS.add(1));
    }

    // ---- flags ----

    @Test
    void animalsMode_usesTheFixedListAndTheDefaultConfidence() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(withFlags());

        assertEquals("animals", arguments.mode());
        assertEquals(CocoClasses.ANIMALS, arguments.classIds());
        assertEquals(ArgumentParser.DEFAULT_OBJECT_CONFIDENCE, arguments.confidence());
    }

    @Test
    void animalsMode_readsConfidence() throws Exception {
        assertEquals(0.6, ArgumentParser.parseTrackingArguments(withFlags("--confidence", "0.6")).confidence());
    }

    @Test
    void animalsMode_rejectsABadConfidence() {
        for (String bad : new String[] {"0", "1.5", "abc"}) {
            assertEquals(ArgumentParser.Problem.BAD_USAGE, refusal(withFlags("--confidence", bad)).getProblem(), bad);
        }
    }

    @Test
    void animalsMode_refusesClassesAndPointsToTheObjectsMode() {
        ArgumentParser.ArgumentException e = refusal(withFlags("--classes", "cat"));

        assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem());
        assertTrue(e.getMessage().contains("--mode objects --classes"), e.getMessage());
    }

    @Test
    void animalsMode_refusesTheFlagsOfOtherModes() {
        assertEquals(ArgumentParser.Problem.BAD_USAGE, refusal(withFlags("--color", "FF0000")).getProblem());
        assertEquals(ArgumentParser.Problem.BAD_USAGE, refusal(withFlags("--threshold", "10")).getProblem());
        assertEquals(ArgumentParser.Problem.BAD_USAGE, refusal(withFlags("--box", "1,2,3,4")).getProblem());
    }

    @Test
    void objectsMode_stillTakesAnyClasses() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(new String[] {
            "--input", "i", "--output", "o", "--summary", "s", "--mode", "objects", "--classes", "person"});

        assertEquals(java.util.Set.of(1), arguments.classIds());
    }

    // ---- the class filter, on made-up model output ----

    private static float[][] quietLogits(int queries) {
        float[][] logits = new float[queries][CocoClasses.COLUMNS];
        for (float[] row : logits) {
            java.util.Arrays.fill(row, -10f);
        }
        return logits;
    }

    @Test
    void theAnimalFilterReportsAnimalsAndNeverPeopleOrCars() {
        float[][] boxes = {{0.2f, 0.5f, 0.2f, 0.2f}, {0.5f, 0.5f, 0.2f, 0.2f}, {0.8f, 0.5f, 0.2f, 0.2f}, {0.5f, 0.2f, 0.2f, 0.2f}};
        float[][] logits = quietLogits(4);
        logits[0][1] = 6f;                      // person: very confident
        logits[1][CocoClasses.idOf("cat")] = 5f;
        logits[2][CocoClasses.idOf("car")] = 6f;
        logits[3][CocoClasses.idOf("giraffe")] = 4f;

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 100, 100, CocoClasses.ANIMALS, 0.4f);

        assertEquals(List.of("cat", "giraffe"), found.stream().map(Detection::label).toList());
    }

    @Test
    void aPersonWithAFaintCatScoreIsNotReportedAsACat() {
        float[][] boxes = {{0.5f, 0.5f, 0.4f, 0.4f}};
        float[][] logits = quietLogits(1);
        logits[0][1] = 6f;                       // a confident person
        logits[0][CocoClasses.idOf("cat")] = -3f; // and a 5% cat

        assertTrue(OnnxObjectDetector.decode(boxes, logits, 100, 100, CocoClasses.ANIMALS, 0.4f).isEmpty());
    }

    // ---- a full run (needs the model; skipped without it and on Windows) ----

    @Test
    void run_onTheFixtureVideoWritesTheTracksAndTheSummaryNamesTheAnimals(@TempDir Path dir) throws Exception {
        assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"),
                "ONNX Runtime crashes the JVM next to the JDK's old msvcp140.dll on Windows");
        assumeTrue(Files.isRegularFile(OnnxObjectDetector.defaultModelPath()),
                "RF-DETR model not downloaded (processor/scripts/download-models.sh)");
        String[] args = {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("o.tracks.csv").toString(),
            "--summary", dir.resolve("o.summary.json").toString(),
            "--mode", "animals", "--confidence", "0.5", "--fps", "2"};

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(args));

        List<String> rows = Files.readAllLines(dir.resolve("o.tracks.csv"));
        assertEquals("timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h", rows.get(0));
        String summary = Files.readString(dir.resolve("o.summary.json"));
        assertTrue(summary.contains("\"mode\": \"animals\""), summary);
        assertTrue(summary.contains("\"classes\": [\"bird\", \"cat\", \"dog\", \"horse\", \"sheep\", \"cow\", \"elephant\", \"bear\", \"zebra\", \"giraffe\"]"), summary);
        assertTrue(summary.contains("\"confidence\": 0.5"), summary);
    }
}
