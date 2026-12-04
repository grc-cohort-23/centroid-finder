/**
 * One thing a Detector found in a single frame.
 *
 * The centroid is in pixels of the decoded frame (origin top-left, x to the right, y down), as
 * in Coordinate. The size is the number of pixels in the detected region. A detector with no
 * score, like the color detector, reports a confidence of 1.0.
 *
 * Bounding boxes (the box_* columns in docs/planning/tracksFormat.md) are not here yet: the
 * color pipeline's Group has no box, so they arrive with the TrackingApp task (M1-B2).
 *
 * @param label the class name, for example "car"; the color detector uses "target"
 * @param confidence the detector's score from 0.0 to 1.0
 * @param centroid where the detection is in the frame
 * @param size the number of pixels in the detected region
 */
public record Detection(String label, double confidence, Coordinate centroid, int size) {}
