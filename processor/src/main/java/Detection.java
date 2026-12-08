/**
 * One thing a Detector found in a single frame.
 *
 * The centroid is in pixels of the decoded frame (origin top-left, x to the right, y down), as
 * in Coordinate. The size is the number of pixels in the detected region. A detector with no
 * score, like the color detector, reports a confidence of 1.0.
 *
 * The box is the bounding box written to the box_* columns of the tracks CSV
 * (docs/planning/tracksFormat.md).
 *
 * @param label the class name, for example "car"; the color detector uses "target"
 * @param confidence the detector's score from 0.0 to 1.0
 * @param centroid where the detection is in the frame
 * @param size the number of pixels in the detected region
 * @param box the bounding box of the detected region
 */
public record Detection(String label, double confidence, Coordinate centroid, int size, Box box) {

    /**
     * Makes a detection that has no real bounding box: the box is the single pixel at the
     * centroid. Meant for tests and for callers that only care about the centroid.
     *
     * @param label the class name
     * @param confidence the detector's score from 0.0 to 1.0
     * @param centroid where the detection is in the frame
     * @param size the number of pixels in the detected region
     */
    public Detection(String label, double confidence, Coordinate centroid, int size) {
        this(label, confidence, centroid, size, Box.around(centroid));
    }
}
