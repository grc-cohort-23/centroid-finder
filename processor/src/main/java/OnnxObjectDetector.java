import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds everyday objects (people, cars, cats, cups, ...) with RF-DETR Nano, a detector trained on the
 * 80 COCO classes, run through ONNX Runtime. Only detection happens here: it says what kind of thing
 * is where, never who someone is.
 *
 * The model file is not part of the repository; {@code processor/scripts/download-models.sh} fetches
 * it. If it is missing or cannot be loaded the constructor throws {@link ModelLoadException}, which
 * {@link TrackingApp} turns into exit code 7. A native library that will not load surfaces as a
 * {@link LinkageError}, which gets the same exit code.
 *
 * <h2>The model, as checked on the exported file</h2>
 * <ul>
 *   <li>Input {@code input}: float32 {@code [1, 3, 384, 384]}, RGB, channels first. The frame is
 *       stretched to 384 x 384 (no letterboxing), divided by 255, then normalized with the ImageNet
 *       mean and standard deviation.</li>
 *   <li>Output {@code dets}: {@code [1, 300, 4]}, one box per query as center x, center y, width, height,
 *       each as a fraction (0 to 1) of the input.</li>
 *   <li>Output {@code labels}: {@code [1, 300, 91]}, one raw score (logit) per COCO category id for every
 *       query. A sigmoid turns a logit into a probability. See {@link CocoClasses}.</li>
 *   <li>The model picks its own 300 candidates and needs no non-maximum suppression: each object is
 *       claimed by one query.</li>
 * </ul>
 *
 * Detections are in pixels of the frame that was passed in, strongest first.
 */
public class OnnxObjectDetector implements Detector, AutoCloseable {

    /** The model file's name inside the models folder. */
    public static final String MODEL_FILE = "rfdetr-nano.onnx";

    /** Detections below this probability are dropped unless the caller picks another value. */
    public static final float DEFAULT_CONFIDENCE = 0.4f;

    /** The side of the square the model takes as input. */
    static final int INPUT_SIZE = 384;

    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final String inputName;
    private final Set<Integer> classIds;
    private final float minConfidence;

    /**
     * Loads the model.
     *
     * @param modelFile the path of the RF-DETR .onnx file
     * @param classIds the COCO category ids to keep, or null to keep every class
     * @param minConfidence detections with a lower probability are dropped (0 to 1)
     * @throws ModelLoadException if the file does not exist or ONNX Runtime cannot load it
     */
    public OnnxObjectDetector(Path modelFile, Set<Integer> classIds, float minConfidence) {
        if (!Files.isRegularFile(modelFile)) {
            throw new ModelLoadException("RF-DETR model not found at " + modelFile
                    + " (run processor/scripts/download-models.sh)", null);
        }
        this.classIds = classIds == null ? null : Set.copyOf(classIds);
        this.minConfidence = minConfidence;
        try {
            this.environment = OrtEnvironment.getEnvironment();
            this.session = environment.createSession(modelFile.toString(), new OrtSession.SessionOptions());
            this.inputName = session.getInputNames().iterator().next();
        } catch (OrtException e) {
            throw new ModelLoadException("RF-DETR model could not be loaded from " + modelFile + ": " + e.getMessage(), e);
        }
    }

    /**
     * Where the model file is looked for: {@code $MODELS_DIR} when that is set, otherwise
     * {@code processor/models} (running from the repository root) or {@code models} (running from
     * the processor folder), whichever has the file. Same rule as {@link YuNetFaceDetector#defaultModelPath()}.
     *
     * @return the path to try; it may not exist
     */
    public static Path defaultModelPath() {
        String override = System.getenv("MODELS_DIR");
        if (override != null && !override.isBlank()) {
            return Path.of(override).resolve(MODEL_FILE);
        }
        Path fromRoot = Path.of("processor", "models", MODEL_FILE);
        return Files.isRegularFile(fromRoot) ? fromRoot : Path.of("models", MODEL_FILE);
    }

    /**
     * Finds the objects in one frame.
     *
     * @param frame the decoded video frame
     * @return the detections, strongest first; empty when nothing scored high enough
     * @throws ModelLoadException if ONNX Runtime fails while running the model
     */
    @Override
    public List<Detection> detect(BufferedImage frame) {
        float[] input = toInputTensor(frame);
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input),
                new long[] {1, 3, INPUT_SIZE, INPUT_SIZE});
             OrtSession.Result result = session.run(Map.of(inputName, tensor))) {
            float[][][] boxes = (float[][][]) result.get("dets").orElseThrow().getValue();
            float[][][] logits = (float[][][]) result.get("labels").orElseThrow().getValue();
            return decode(boxes[0], logits[0], frame.getWidth(), frame.getHeight(), classIds, minConfidence);
        } catch (OrtException e) {
            throw new ModelLoadException("RF-DETR failed while detecting: " + e.getMessage(), e);
        }
    }

    /**
     * Turns a frame into the model's input: stretched to 384 x 384, RGB, scaled to 0..1, normalized,
     * channels first.
     *
     * @param frame the decoded video frame
     * @return {@code 3 * 384 * 384} floats: all red values, then all green, then all blue
     */
    static float[] toInputTensor(BufferedImage frame) {
        BufferedImage resized = new BufferedImage(INPUT_SIZE, INPUT_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = resized.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(frame, 0, 0, INPUT_SIZE, INPUT_SIZE, null);
        } finally {
            g.dispose();
        }

        int plane = INPUT_SIZE * INPUT_SIZE;
        float[] data = new float[3 * plane];
        int[] pixels = resized.getRGB(0, 0, INPUT_SIZE, INPUT_SIZE, null, 0, INPUT_SIZE);
        for (int i = 0; i < plane; i++) {
            int rgb = pixels[i];
            data[i] = (((rgb >> 16) & 0xFF) / 255f - MEAN[0]) / STD[0];
            data[plane + i] = (((rgb >> 8) & 0xFF) / 255f - MEAN[1]) / STD[1];
            data[2 * plane + i] = ((rgb & 0xFF) / 255f - MEAN[2]) / STD[2];
        }
        return data;
    }

    /**
     * Turns the model's two outputs into detections in frame pixels.
     *
     * For each of the 300 queries the best allowed class is taken, its logit becomes a probability, and
     * the query is kept when that is at least {@code minConfidence}. With a class filter only the allowed
     * classes compete, so a query that is "person" at 0.9 is not reported as "car" at 0.05 when only
     * cars were asked for. The box is converted from center and size (fractions) to a top-left corner and
     * size (pixels) and kept inside the frame.
     *
     * @param boxes {@code [300][4]}: center x, center y, width, height, each 0 to 1
     * @param logits {@code [300][91]}: one raw score per COCO category id
     * @param frameWidth the width in pixels of the frame the model looked at
     * @param frameHeight the height in pixels of the frame the model looked at
     * @param classIds the category ids to keep, or null for every class
     * @param minConfidence the lowest probability to keep (0 to 1)
     * @return the detections, highest probability first
     */
    static List<Detection> decode(float[][] boxes, float[][] logits, int frameWidth, int frameHeight,
            Set<Integer> classIds, float minConfidence) {
        List<Detection> detections = new ArrayList<>();
        for (int query = 0; query < boxes.length; query++) {
            float[] row = logits[query];
            int bestClass = -1;
            float bestLogit = Float.NEGATIVE_INFINITY;
            for (int category = 1; category < row.length; category++) {
                if (CocoClasses.nameOf(category) == null) {
                    continue;
                }
                if (classIds != null && !classIds.contains(category)) {
                    continue;
                }
                if (row[category] > bestLogit) {
                    bestLogit = row[category];
                    bestClass = category;
                }
            }
            if (bestClass < 0) {
                continue;
            }
            double probability = 1.0 / (1.0 + Math.exp(-bestLogit));
            if (probability < minConfidence) {
                continue;
            }

            float[] box = boxes[query];
            int left = clamp((int) Math.round((box[0] - box[2] / 2.0) * frameWidth), 0, frameWidth - 1);
            int top = clamp((int) Math.round((box[1] - box[3] / 2.0) * frameHeight), 0, frameHeight - 1);
            int right = clamp((int) Math.round((box[0] + box[2] / 2.0) * frameWidth), left + 1, frameWidth);
            int bottom = clamp((int) Math.round((box[1] + box[3] / 2.0) * frameHeight), top + 1, frameHeight);
            Box pixelBox = new Box(left, top, right - left, bottom - top);
            Coordinate centroid = new Coordinate(left + pixelBox.width() / 2, top + pixelBox.height() / 2);
            detections.add(new Detection(CocoClasses.nameOf(bestClass), probability, centroid,
                    pixelBox.width() * pixelBox.height(), pixelBox));
        }
        detections.sort(Comparator.comparingDouble(Detection::confidence).reversed());
        return detections;
    }

    private static int clamp(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    /** Releases the model. */
    @Override
    public void close() {
        try {
            session.close();
        } catch (OrtException e) {
            // Nothing useful can be done about a failed close; the JVM is about to end the job anyway.
        }
    }
}
