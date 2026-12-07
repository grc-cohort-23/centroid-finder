/**
 * A rectangular area of an image, in pixels. The top-left pixel of the image
 * is (x:0, y:0); x increases to the right and y increases downward, the same
 * as Coordinate.
 *
 * The rectangle covers the columns x to x + width - 1 and the rows y to
 * y + height - 1. It may reach past the edge of an image; only the part that
 * overlaps the image matters.
 *
 * @param x the left edge (0 or more)
 * @param y the top edge (0 or more)
 * @param width the width in pixels (1 or more)
 * @param height the height in pixels (1 or more)
 */
public record Region(int x, int y, int width, int height) {

  /**
   * @throws IllegalArgumentException if x or y is negative, or width or
   *     height is not positive
   */
  public Region {
    if (x < 0 || y < 0) {
      throw new IllegalArgumentException("Region x and y must be 0 or more.");
    }
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException("Region width and height must be 1 or more.");
    }
  }

  /**
   * Returns true if the pixel at (px, py) is inside this region.
   *
   * @param px the pixel's column
   * @param py the pixel's row
   * @return whether the pixel is inside the region
   */
  public boolean contains(int px, int py) {
    // Compare as longs so a huge width or height cannot overflow.
    return px >= x && py >= y
        && px < (long) x + width
        && py < (long) y + height;
  }

  /**
   * Parses a region written as "x,y,width,height", for example "40,60,300,200".
   *
   * @param text the text to parse
   * @return the region it describes
   * @throws IllegalArgumentException if the text is not four whole numbers
   *     separated by commas, or the numbers are not a valid region
   */
  public static Region parse(String text) {
    if (text == null || !text.matches("\\d+,\\d+,\\d+,\\d+")) {
      throw new IllegalArgumentException(
          "Region must be four whole numbers: x,y,width,height (for example 40,60,300,200).");
    }

    String[] parts = text.split(",");
    try {
      return new Region(
          Integer.parseInt(parts[0]),
          Integer.parseInt(parts[1]),
          Integer.parseInt(parts[2]),
          Integer.parseInt(parts[3]));
    } catch (NumberFormatException e) {
      // Only reachable when a number is too large for an int.
      throw new IllegalArgumentException("Region numbers are too large.");
    }
  }
}
