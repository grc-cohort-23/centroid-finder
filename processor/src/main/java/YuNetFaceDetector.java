import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bytedeco.javacpp.PointerScope;
import org.bytedeco.javacpp.indexer.FloatIndexer;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_objdetect.FaceDetectorYN;

/**
 * Finds faces with YuNet, a small face detector (MIT license) that runs through OpenCV's
 * {@code FaceDetectorYN}, which JavaCV already bundles. Only detection happens here: it says where
 * faces are, never whose they are.
 *
 * The model file is not part of the repository. {@code processor/scripts/download-models.sh} fetches
 * it. If it is missing or cannot be loaded, the constructor throws {@link ModelLoadException}, which
 * {@link TrackingApp} turns into exit code 7.
 *
 * Detections are in pixels of the frame, strongest first, each with the model's score as confidence.
 */
public class YuNetFaceDetector implements Detector {
    /** The label every face detection gets. */
    public static final String LABEL = "face";

    /** The model file's name inside the models folder. */
    public static final String MODEL_FILE = "face_detection_yunet_2023mar.onnx";

    /** Faces scoring below this are dropped (OpenCV's sample uses 0.9; 0.6 keeps small faces). */
    static final float SCORE_THRESHOLD = 0.6f;

    /** How much two boxes may overlap before the weaker one is dropped as a duplicate. */
    static final float NMS_THRESHOLD = 0.3f;

    /** The most candidate faces kept before the overlap filter. */
    static final int TOP_K = 5000;

    /** OpenCV's default DNN backend (cv::dnn::DNN_BACKEND_DEFAULT). */
    private static final int BACKEND_DEFAULT = 0;

    /** Run on the CPU (cv::dnn::DNN_TARGET_CPU). */
    private static final int TARGET_CPU = 0;

    private final Java2DFrameConverter toFrame = new Java2DFrameConverter();
    private final OpenCVFrameConverter.ToMat toMat = new OpenCVFrameConverter.ToMat();
    private final FaceDetectorYN detector;
    private int inputWidth;
    private int inputHeight;

    /**
     * Loads the model.
     *
     * @param modelFile the path of the YuNet .onnx file
     * @throws ModelLoadException if the file does not exist or OpenCV cannot load it
     */
    public YuNetFaceDetector(Path modelFile) {
        if (!Files.isRegularFile(modelFile)) {
            throw new ModelLoadException("YuNet model not found at " + modelFile
                    + " (run processor/scripts/download-models.sh)", null);
        }
        try {
            this.inputWidth = 320;
            this.inputHeight = 320;
            this.detector = FaceDetectorYN.create(modelFile.toString(), "", new Size(inputWidth, inputHeight),
                    SCORE_THRESHOLD, NMS_THRESHOLD, TOP_K, BACKEND_DEFAULT, TARGET_CPU);
        } catch (RuntimeException e) {
            throw new ModelLoadException("YuNet model could not be loaded from " + modelFile + ": " + e.getMessage(), e);
        }
    }

    /**
     * Where the model file is looked for: {@code $MODELS_DIR} when that is set, otherwise
     * {@code processor/models} (running from the repository root) or {@code models} (running from
     * the processor folder), whichever has the file.
     *
     * @return the path the model is expected at; it may not exist
     */
    public static Path defaultModelPath() {
        String configured = System.getenv("MODELS_DIR");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured, MODEL_FILE);
        }
        Path fromRoot = Path.of("processor", "models", MODEL_FILE);
        return Files.isRegularFile(fromRoot) ? fromRoot : Path.of("models", MODEL_FILE);
    }

    /**
     * Finds the faces in one frame.
     *
     * @param frame the decoded video frame
     * @return one detection per face, strongest first; empty when no face was found
     */
    @Override
    public List<Detection> detect(BufferedImage frame) {
        List<Detection> detections = new ArrayList<>();
        try (PointerScope scope = new PointerScope()) {
            Mat image = toMat.convert(toFrame.convert(frame));
            // The model needs to be told the frame size whenever it changes.
            if (frame.getWidth() != inputWidth || frame.getHeight() != inputHeight) {
                inputWidth = frame.getWidth();
                inputHeight = frame.getHeight();
                detector.setInputSize(new Size(inputWidth, inputHeight));
            }

            Mat faces = new Mat();
            detector.detect(image, faces);
            if (faces.empty()) {
                return detections;
            }

            // Each row is x, y, width, height, ten landmark coordinates, then the score.
            FloatIndexer rows = faces.createIndexer();
            for (long row = 0; row < faces.rows(); row++) {
                int x = Math.max(0, Math.round(rows.get(row, 0)));
                int y = Math.max(0, Math.round(rows.get(row, 1)));
                int width = Math.min(inputWidth - x, Math.round(rows.get(row, 2)));
                int height = Math.min(inputHeight - y, Math.round(rows.get(row, 3)));
                if (width < 1 || height < 1) {
                    continue;
                }
                double score = Math.max(0.0, Math.min(1.0, rows.get(row, 14)));
                Coordinate center = new Coordinate(x + width / 2, y + height / 2);
                detections.add(new Detection(LABEL, score, center, width * height, new Box(x, y, width, height)));
            }
        }
        detections.sort(Comparator.comparingDouble(Detection::confidence).reversed());
        return detections;
    }
}
