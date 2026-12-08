import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link YuNetFaceDetector}. The model file is downloaded by
 * {@code processor/scripts/download-models.sh} and is never committed, so the tests that need it
 * are skipped when it is not there (CI runs the script first, so they run there).
 *
 * No test here has a real face in it: the repository must not carry photos of people, and a drawn
 * face is not a reliable test for a learned detector. What is checked is that the model loads, that
 * it runs on frames of different sizes, and that things that are not faces are not reported.
 */
public class YuNetFaceDetectorTest {

    private static Path modelPath() {
        // Tests run from the processor folder.
        return Path.of("models", YuNetFaceDetector.MODEL_FILE);
    }

    private static BufferedImage frame(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image;
    }

    // A path with no file behind it is a model-loading failure (exit code 7), not a crash
    @Test
    void missingModel_throwsModelLoadException(@TempDir Path dir) {
        ModelLoadException e = assertThrows(ModelLoadException.class,
                () -> new YuNetFaceDetector(dir.resolve("nope.onnx")));

        assertTrue(e.getMessage().contains("download-models.sh"), e.getMessage());
    }

    // A file that is not a model is also a loading failure
    @Test
    void notAModel_throwsModelLoadException(@TempDir Path dir) throws Exception {
        Path bogus = dir.resolve("bogus.onnx");
        Files.writeString(bogus, "this is not an onnx file");

        assertThrows(ModelLoadException.class, () -> new YuNetFaceDetector(bogus));
    }

    // MODELS_DIR is not set in the tests, so the default points at the models folder
    @Test
    void defaultModelPath_endsWithTheModelFile() {
        assertTrue(YuNetFaceDetector.defaultModelPath().endsWith(YuNetFaceDetector.MODEL_FILE));
    }

    // Plain frames of two different sizes have no faces, and the model copes with the size change
    @Test
    void framesWithoutFaces_reportNothing_atAnySize() {
        Assumptions.assumeTrue(Files.isRegularFile(modelPath()), "model not downloaded");
        YuNetFaceDetector detector = new YuNetFaceDetector(modelPath());

        List<Detection> small = detector.detect(frame(160, 120, Color.BLACK));
        List<Detection> large = detector.detect(frame(640, 480, Color.GRAY));
        List<Detection> smallAgain = detector.detect(frame(160, 120, Color.WHITE));

        assertEquals(List.of(), small);
        assertEquals(List.of(), large);
        assertEquals(List.of(), smallAgain);
    }

    // The red square of the fixture video is not a face
    @Test
    void fixtureBallFrame_hasNoFace() throws Exception {
        Assumptions.assumeTrue(Files.isRegularFile(modelPath()), "model not downloaded");
        YuNetFaceDetector detector = new YuNetFaceDetector(modelPath());
        BufferedImage image = frame(160, 120, Color.BLACK);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(20, 50, 20, 20);
        graphics.dispose();

        assertTrue(detector.detect(image).isEmpty());
    }
}
