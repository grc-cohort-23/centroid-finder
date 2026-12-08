/**
 * A rectangle in a frame, in pixels: the top-left corner, then the width and height.
 * The origin is the top-left of the frame, x grows to the right and y grows downward, as in
 * {@link Coordinate}.
 *
 * @param x the left edge
 * @param y the top edge
 * @param width the number of pixel columns the box covers (at least 1)
 * @param height the number of pixel rows the box covers (at least 1)
 */
public record Box(int x, int y, int width, int height) {

    /**
     * Makes the smallest possible box, one pixel, around a point. Used when a detection has no
     * real box to report.
     *
     * @param point the pixel to put the box on
     * @return a 1 by 1 box at that pixel
     */
    public static Box around(Coordinate point) {
        return new Box(point.x(), point.y(), 1, 1);
    }

    /**
     * Measures how much this box overlaps another one: the area they share divided by the area
     * they cover together (intersection over union). 0.0 means they do not touch and 1.0 means
     * they are the same box. Trackers use it to decide whether two boxes in neighboring frames
     * are the same object.
     *
     * @param other the box to compare with
     * @return a number from 0.0 to 1.0
     */
    public double iou(Box other) {
        long overlapWidth = Math.min((long) x + width, (long) other.x + other.width) - Math.max(x, other.x);
        long overlapHeight = Math.min((long) y + height, (long) other.y + other.height) - Math.max(y, other.y);
        if (overlapWidth <= 0 || overlapHeight <= 0) {
            return 0.0;
        }
        double overlap = (double) overlapWidth * overlapHeight;
        double union = (double) width * height + (double) other.width * other.height - overlap;
        return overlap / union;
    }
}
