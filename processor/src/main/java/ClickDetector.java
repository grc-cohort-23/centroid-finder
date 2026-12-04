import java.awt.image.BufferedImage;
import java.util.List;

import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_tracking.TrackerCSRT;

/**
 * A stateful Detector that uses OpenCV's CSRT algorithm to track whatever was in the initial
 * bounding box on the first frame, without needing a colour or a model file.
 *
 * <p>The first call to {@link #detect} initialises the CSRT tracker from the box given at
 * construction time and returns that box as the detection. Every subsequent call updates the
 * tracker and returns the new position, or an empty list when the tracker reports that it has
 * lost the target.
 *
 * <p>Because this class holds native OpenCV resources, callers should close it when done:
 * <pre>
 *   try (ClickDetector d = new ClickDetector(box)) { ... }
 * </pre>
 */
public class ClickDetector implements Detector, AutoCloseable {

    private final Box initialBox;
    private TrackerCSRT csrt;
    private final Java2DFrameConverter j2dConverter;
    private final OpenCVFrameConverter.ToMat matConverter;

    /**
     * @param initialBox the bounding box on the first frame, in pixels (x, y, w, h)
     */
    public ClickDetector(Box initialBox) {
        this.initialBox = initialBox;
        this.j2dConverter = new Java2DFrameConverter();
        this.matConverter = new OpenCVFrameConverter.ToMat();
    }

    /**
     * On the first call: initialises the CSRT tracker from the initial box and returns it as a
     * detection. On later calls: updates the tracker and returns the new position, or an empty
     * list when the tracker loses the target.
     *
     * @param frame the decoded video frame
     * @return a single-element list with a "target" detection, or empty when tracking was lost
     */
    @Override
    public List<Detection> detect(BufferedImage frame) {
        Mat mat = matConverter.convert(j2dConverter.convert(frame));

        if (csrt == null) {
            csrt = TrackerCSRT.create();
            Rect initRect = new Rect(initialBox.x(), initialBox.y(), initialBox.width(), initialBox.height());
            csrt.init(mat, initRect);
            return detectionFrom(initialBox);
        }

        Rect result = new Rect();
        boolean found = csrt.update(mat, result);
        if (!found) return List.of();

        Box box = new Box(result.x(), result.y(), result.width(), result.height());
        return detectionFrom(box);
    }

    /** Releases the native CSRT tracker and frame converters. */
    @Override
    public void close() {
        if (csrt != null) {
            csrt.close();
            csrt = null;
        }
        matConverter.close();
    }

    private List<Detection> detectionFrom(Box box) {
        Coordinate centroid = new Coordinate(
                box.x() + box.width() / 2,
                box.y() + box.height() / 2);
        return List.of(new Detection("target", 1.0, centroid, box.width() * box.height(), box));
    }
}
