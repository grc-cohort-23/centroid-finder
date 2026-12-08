/**
 * A straight line between two points of a frame, in pixels (origin top-left, x to the right, y down),
 * used by the cars mode to count what crosses it.
 *
 * The line has a direction, from the first point to the second, and two sides. Looking along the line
 * from the first point towards the second on the screen, one side is on your left hand and the other on
 * your right. A line drawn from the bottom of the frame to the top (for example {@code 60,119,60,0})
 * has the screen's left half on its left and the right half on its right, so something moving rightwards
 * crosses it "left to right".
 *
 * @param x1 x of the first point
 * @param y1 y of the first point
 * @param x2 x of the second point
 * @param y2 y of the second point
 */
public record Line(int x1, int y1, int x2, int y2) {

    /** The two points must differ: a line needs a direction. */
    public Line {
        if (x1 == x2 && y1 == y2) {
            throw new IllegalArgumentException("A line needs two different points");
        }
    }

    /**
     * Reads {@code x1,y1,x2,y2}, four whole numbers separated by commas.
     *
     * @param text the text to read, for example {@code 60,119,60,0}
     * @return the line
     * @throws IllegalArgumentException if the text is not four whole numbers, or the two points are the same
     *         ({@link NumberFormatException} is one kind of {@code IllegalArgumentException})
     */
    public static Line parse(String text) {
        String[] parts = text.split(",", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("A line is four numbers: x1,y1,x2,y2");
        }
        return new Line(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()));
    }

    /**
     * The line as {@code x1,y1,x2,y2}, the form {@link #parse(String)} reads.
     *
     * @return the text form
     */
    public String asText() {
        return x1 + "," + y1 + "," + x2 + "," + y2;
    }

    /**
     * Says which side of the line a point is on, as a signed number: negative on the line's left-hand side,
     * positive on its right-hand side, and 0 exactly on the line (extended without end). The size is
     * the point's distance from the line times the line's length, so it is only good for its sign and for
     * working out where a movement crosses the line.
     *
     * @param px x of the point
     * @param py y of the point
     * @return the signed side value
     */
    public double side(double px, double py) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        return dx * (py - y1) - dy * (px - x1);
    }
}
