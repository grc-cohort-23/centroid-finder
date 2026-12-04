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
}
