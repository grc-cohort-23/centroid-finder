import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link OnnxObjectDetector}.
 *
 * Most tests feed made-up model outputs to {@link OnnxObjectDetector#decode} and a made-up frame to
 * {@link OnnxObjectDetector#toInputTensor}: that is the fiddly part (a wrong box format or a missed
 * sigmoid gives wrong results with no error), and it needs neither the model file nor ONNX Runtime's native
 * library. The few tests that run the real model skip themselves when the model file is not there
 * ({@code processor/scripts/download-models.sh} fetches it) and on Windows, where the JDK's bundled
 * old {@code msvcp140.dll} crashes the whole JVM when ONNX Runtime starts (current Visual C++ runtimes and
 * Linux, which CI and Docker use, are fine).
 */
public class OnnxObjectDetectorTest {

    private static final int COLUMNS = CocoClasses.COLUMNS;

    /** A model output with one row per query, every logit very low, so nothing is detected by default. */
    private static float[][] quietLogits(int queries) {
        float[][] logits = new float[queries][COLUMNS];
        for (float[] row : logits) {
            java.util.Arrays.fill(row, -10f);
        }
        return logits;
    }

    private static final int PERSON = 1;
    private static final int CAR = 3;
    private static final int CAT = 17;

    // ---- decode ----

    @Test
    void decode_turnsCenterAndSizeFractionsIntoAPixelBox() {
        float[][] boxes = {{0.5f, 0.5f, 0.25f, 0.5f}};
        float[][] logits = quietLogits(1);
        logits[0][CAT] = 4f; // sigmoid(4) = 0.982

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 640, 480, null, 0.4f);

        assertEquals(1, found.size());
        Detection d = found.get(0);
        assertEquals("cat", d.label());
        assertEquals(0.982, d.confidence(), 0.001, "the logit goes through a sigmoid");
        // Center (320, 240), 160 wide, 240 tall: left 240, top 120.
        assertEquals(new Box(240, 120, 160, 240), d.box());
        assertEquals(new Coordinate(320, 240), d.centroid());
        assertEquals(160 * 240, d.size());
    }

    @Test
    void decode_dropsQueriesBelowTheConfidence() {
        float[][] boxes = {{0.5f, 0.5f, 0.2f, 0.2f}, {0.2f, 0.2f, 0.1f, 0.1f}};
        float[][] logits = quietLogits(2);
        logits[0][PERSON] = 0f;  // 0.5
        logits[1][PERSON] = 2f;  // 0.88

        assertEquals(1, OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.6f).size());
        assertEquals(2, OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.4f).size());
        assertEquals(0, OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.95f).size());
    }

    @Test
    void decode_takesTheBestClassOfEachQuery() {
        float[][] boxes = {{0.5f, 0.5f, 0.2f, 0.2f}};
        float[][] logits = quietLogits(1);
        logits[0][PERSON] = 1f;
        logits[0][CAR] = 3f;

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.4f);

        assertEquals(List.of("car"), found.stream().map(Detection::label).toList());
    }

    @Test
    void decode_classFilterKeepsOnlyTheAskedForClasses() {
        float[][] boxes = {{0.3f, 0.3f, 0.2f, 0.2f}, {0.7f, 0.7f, 0.2f, 0.2f}};
        float[][] logits = quietLogits(2);
        logits[0][PERSON] = 5f;
        logits[1][CAR] = 5f;

        List<Detection> onlyCars = OnnxObjectDetector.decode(boxes, logits, 100, 100, Set.of(CAR), 0.4f);

        assertEquals(List.of("car"), onlyCars.stream().map(Detection::label).toList());
    }

    @Test
    void decode_aFilteredOutClassIsNotRelabelledAsAnAllowedOne() {
        // The query is a confident person (0.99) and only a faint car (0.0001). Asking for cars must not
        // report it: only the allowed classes compete, and the faint car is under the confidence.
        float[][] boxes = {{0.5f, 0.5f, 0.4f, 0.4f}};
        float[][] logits = quietLogits(1);
        logits[0][PERSON] = 5f;
        logits[0][CAR] = -9f;

        assertTrue(OnnxObjectDetector.decode(boxes, logits, 100, 100, Set.of(CAR), 0.4f).isEmpty());
    }

    @Test
    void decode_ignoresColumnZeroAndTheGapsInTheCocoIds() {
        float[][] boxes = {{0.5f, 0.5f, 0.2f, 0.2f}};
        float[][] logits = quietLogits(1);
        logits[0][0] = 9f;   // not a class
        logits[0][12] = 9f;  // a gap: there is no COCO category 12
        logits[0][83] = 9f;  // a gap: there is no COCO category 83

        assertTrue(OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.4f).isEmpty());
    }

    @Test
    void decode_sortsStrongestFirst() {
        float[][] boxes = {{0.2f, 0.2f, 0.1f, 0.1f}, {0.5f, 0.5f, 0.1f, 0.1f}, {0.8f, 0.8f, 0.1f, 0.1f}};
        float[][] logits = quietLogits(3);
        logits[0][PERSON] = 1f;
        logits[1][PERSON] = 6f;
        logits[2][PERSON] = 3f;

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 100, 100, null, 0.4f);

        assertEquals(List.of(50, 80, 20), found.stream().map(d -> d.centroid().x()).toList());
    }

    @Test
    void decode_keepsBoxesInsideTheFrameAndAtLeastOnePixel() {
        // One box hangs over every edge; one is far smaller than a pixel.
        float[][] boxes = {{0.5f, 0.5f, 1.4f, 1.4f}, {0.5f, 0.5f, 0.0001f, 0.0001f}};
        float[][] logits = quietLogits(2);
        logits[0][PERSON] = 5f;
        logits[1][CAR] = 5f;

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 200, 100, null, 0.4f);

        Detection huge = found.stream().filter(d -> d.label().equals("person")).findFirst().orElseThrow();
        assertEquals(new Box(0, 0, 200, 100), huge.box());
        Detection tiny = found.stream().filter(d -> d.label().equals("car")).findFirst().orElseThrow();
        assertTrue(tiny.box().width() >= 1 && tiny.box().height() >= 1);
    }

    // ---- input preparation ----

    @Test
    void toInputTensor_isChannelsFirstNormalizedAndStretchedTo384() {
        BufferedImage frame = new BufferedImage(60, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = frame.createGraphics();
        g.setColor(new Color(255, 0, 0));
        g.fillRect(0, 0, 60, 20);
        g.dispose();

        float[] data = OnnxObjectDetector.toInputTensor(frame);

        int plane = OnnxObjectDetector.INPUT_SIZE * OnnxObjectDetector.INPUT_SIZE;
        assertEquals(3 * plane, data.length);
        // Pure red: R = (1 - 0.485) / 0.229, G = (0 - 0.456) / 0.224, B = (0 - 0.406) / 0.225.
        assertEquals((1f - 0.485f) / 0.229f, data[0], 1e-4);
        assertEquals((0f - 0.456f) / 0.224f, data[plane], 1e-4);
        assertEquals((0f - 0.406f) / 0.225f, data[2 * plane], 1e-4);
        assertEquals(data[0], data[plane - 1], 1e-4, "the whole red plane is the same value for a solid frame");
    }

    // ---- the real model (skipped without the file, and on Windows) ----

    private static void assumeModelCanRun() {
        assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"),
                "ONNX Runtime crashes the JVM next to the JDK's old msvcp140.dll on Windows");
        assumeTrue(Files.isRegularFile(OnnxObjectDetector.defaultModelPath()),
                "RF-DETR model not downloaded (processor/scripts/download-models.sh)");
    }

    @Test
    void aMissingModelIsReportedAsAModelLoadException(@TempDir Path dir) {
        ModelLoadException e = assertThrows(ModelLoadException.class,
                () -> new OnnxObjectDetector(dir.resolve("nope.onnx"), null, 0.4f));

        assertTrue(e.getMessage().contains("download-models.sh"), e.getMessage());
    }

    @Test
    void theRealModelRunsOnAFrameAndReturnsOnlyValidDetections() {
        assumeModelCanRun();
        BufferedImage frame = new BufferedImage(320, 240, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = frame.createGraphics();
        g.setColor(new Color(90, 120, 160));
        g.fillRect(0, 0, 320, 240);
        g.dispose();

        try (OnnxObjectDetector detector = new OnnxObjectDetector(OnnxObjectDetector.defaultModelPath(), null, 0.3f)) {
            List<Detection> found = detector.detect(frame);

            for (Detection d : found) {
                assertNotNullLabel(d);
                assertTrue(d.confidence() >= 0.3 && d.confidence() <= 1.0);
                assertTrue(d.box().x() >= 0 && d.box().y() >= 0);
                assertTrue(d.box().x() + d.box().width() <= 320 && d.box().y() + d.box().height() <= 240);
            }
            // Running twice on the same frame gives the same answer: nothing is carried between frames.
            assertEquals(found.size(), detector.detect(frame).size());
        }
    }

    private static void assertNotNullLabel(Detection d) {
        assertFalse(d.label() == null || d.label().isBlank());
        assertTrue(CocoClasses.idOf(d.label()) > 0, "the label is a COCO class name: " + d.label());
    }

    @Test
    void aClassFilterWithNoMatchingClassFindsNothingInAPlainFrame() {
        assumeModelCanRun();
        BufferedImage frame = new BufferedImage(160, 120, BufferedImage.TYPE_3BYTE_BGR);

        try (OnnxObjectDetector detector = new OnnxObjectDetector(OnnxObjectDetector.defaultModelPath(), Set.of(CocoClasses.idOf("giraffe")), 0.9f)) {
            assertTrue(detector.detect(frame).isEmpty());
        }
    }
}
