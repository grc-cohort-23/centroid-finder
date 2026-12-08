import static org.bytedeco.opencv.global.opencv_core.countNonZero;
import static org.bytedeco.opencv.global.opencv_core.findNonZero;
import static org.bytedeco.opencv.global.opencv_imgproc.CHAIN_APPROX_SIMPLE;
import static org.bytedeco.opencv.global.opencv_imgproc.MORPH_ELLIPSE;
import static org.bytedeco.opencv.global.opencv_imgproc.MORPH_OPEN;
import static org.bytedeco.opencv.global.opencv_imgproc.RETR_EXTERNAL;
import static org.bytedeco.opencv.global.opencv_imgproc.THRESH_BINARY;
import static org.bytedeco.opencv.global.opencv_imgproc.boundingRect;
import static org.bytedeco.opencv.global.opencv_imgproc.dilate;
import static org.bytedeco.opencv.global.opencv_imgproc.findContours;
import static org.bytedeco.opencv.global.opencv_imgproc.getStructuringElement;
import static org.bytedeco.opencv.global.opencv_imgproc.morphologyEx;
import static org.bytedeco.opencv.global.opencv_imgproc.threshold;
import static org.bytedeco.opencv.global.opencv_video.createBackgroundSubtractorMOG2;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bytedeco.javacpp.PointerScope;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.MatVector;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_video.BackgroundSubtractorMOG2;

/**
 * Finds moving things by learning what the still background looks like and reporting what differs
 * from it (OpenCV's MOG2 background subtractor, which JavaCV already bundles, so there is no new
 * dependency).
 *
 * For each frame it: asks MOG2 which pixels changed, drops the "shadow" pixels MOG2 marks, removes
 * specks with a small morphological opening, and joins pieces of the same object that are close
 * together (the front and back of a moving object show up as two separate strips, so blobs closer
 * than a tenth of the frame width are merged). Each merged blob becomes one detection, largest
 * first, with the box of the changed pixels inside it.
 *
 * A MotionDetector remembers the background it has learned, so use one per video and feed it the
 * frames in order. The first frame has nothing to compare with, so it reports no motion.
 */
public class MotionDetector implements Detector {
    /** The label every motion detection gets. */
    public static final String LABEL = "motion";

    /** MOG2 marks shadows as 127 and moving pixels as 255; only the latter count. */
    private static final double MOVING_PIXEL_THRESHOLD = 200;

    /** Blobs smaller than this many changed pixels are noise, however small the frame is. */
    private static final int MIN_BLOB_PIXELS = 16;

    /** The smallest blob is also at least this fraction of the frame (one thousandth). */
    private static final int MIN_BLOB_FRAME_DIVISOR = 1000;

    /** Blobs closer together than this fraction of the frame width are joined (a tenth). */
    private static final int MERGE_DISTANCE_FRAME_DIVISOR = 10;

    private final BackgroundSubtractorMOG2 subtractor;
    private final Java2DFrameConverter toFrame = new Java2DFrameConverter();
    private final OpenCVFrameConverter.ToMat toMat = new OpenCVFrameConverter.ToMat();
    private boolean firstFrameSeen = false;

    /** Constructs a detector with OpenCV's usual MOG2 settings and a short memory of 100 frames. */
    public MotionDetector() {
        this.subtractor = createBackgroundSubtractorMOG2(100, 16, true);
    }

    /**
     * Updates the learned background with this frame and reports what moved.
     *
     * @param frame the decoded video frame
     * @return one detection per moving blob, largest first; empty when nothing moved
     */
    @Override
    public List<Detection> detect(BufferedImage frame) {
        List<Detection> detections = new ArrayList<>();
        // Everything native created in here is freed when the scope closes.
        try (PointerScope scope = new PointerScope()) {
            Mat image = toMat.convert(toFrame.convert(frame));

            Mat changed = new Mat();
            subtractor.apply(image, changed);
            // MOG2 has no background yet on the first frame, so it calls every pixel changed. That is
            // not motion: learn the frame and report nothing.
            if (!firstFrameSeen) {
                firstFrameSeen = true;
                return detections;
            }
            Mat moving = new Mat();
            threshold(changed, moving, MOVING_PIXEL_THRESHOLD, 255, THRESH_BINARY);
            morphologyEx(moving, moving, MORPH_OPEN, getStructuringElement(MORPH_ELLIPSE, new Size(3, 3)));

            // Blobs are grouped on a fattened copy, but measured on the thin mask so the box is tight.
            int mergeSize = Math.max(3, frame.getWidth() / MERGE_DISTANCE_FRAME_DIVISOR);
            Mat fattened = new Mat();
            dilate(moving, fattened, getStructuringElement(MORPH_ELLIPSE, new Size(mergeSize, mergeSize)));
            MatVector contours = new MatVector();
            findContours(fattened, contours, RETR_EXTERNAL, CHAIN_APPROX_SIMPLE);

            int minPixels = Math.max(MIN_BLOB_PIXELS, frame.getWidth() * frame.getHeight() / MIN_BLOB_FRAME_DIVISOR);
            for (long i = 0; i < contours.size(); i++) {
                Rect region = boundingRect(contours.get(i));
                Mat blob = new Mat(moving, region);
                int pixels = countNonZero(blob);
                if (pixels < minPixels) {
                    continue;
                }
                Mat points = new Mat();
                findNonZero(blob, points);
                Rect tight = boundingRect(points);
                Box box = new Box(region.x() + tight.x(), region.y() + tight.y(), tight.width(), tight.height());
                Coordinate center = new Coordinate(box.x() + box.width() / 2, box.y() + box.height() / 2);
                detections.add(new Detection(LABEL, 1.0, center, pixels, box));
            }
        }
        detections.sort(Comparator.comparingInt(Detection::size).reversed());
        return detections;
    }
}
