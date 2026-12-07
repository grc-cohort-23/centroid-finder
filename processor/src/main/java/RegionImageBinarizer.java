import java.awt.image.BufferedImage;

/**
 * An ImageBinarizer that only looks inside one rectangular region of the
 * image.
 *
 * It asks another ImageBinarizer to binarize the whole image as usual, then
 * sets every pixel outside the region to 0 (black). Pixels inside the region
 * keep their values. Because the array keeps the image's full size, group
 * centroids found afterwards are still in full-image coordinates.
 *
 * This lets the processor ignore matching colors outside the area the user
 * cares about, without changing the binarizer it wraps.
 */
public class RegionImageBinarizer implements ImageBinarizer {
  private final ImageBinarizer inner;
  private final Region region;

  /**
   * @param inner the binarizer that decides which pixels match
   * @param region the only area whose pixels may stay white
   */
  public RegionImageBinarizer(ImageBinarizer inner, Region region) {
    if (inner == null || region == null) {
      throw new NullPointerException("inner binarizer and region cannot be null");
    }
    this.inner = inner;
    this.region = region;
  }

  /**
   * Binarizes the image with the inner binarizer, then blacks out everything
   * outside the region. Returns a new array; the inner binarizer's array is
   * not changed.
   *
   * @param image the image to binarize
   * @return a binary array the size of the image, with 1s only inside the region
   */
  @Override
  public int[][] toBinaryArray(BufferedImage image) {
    int[][] full = inner.toBinaryArray(image);
    int[][] result = new int[full.length][];

    for (int r = 0; r < full.length; r++) {
      result[r] = new int[full[r].length];
      for (int c = 0; c < full[r].length; c++) {
        if (region.contains(c, r)) {
          result[r][c] = full[r][c];
        }
      }
    }
    return result;
  }

  /** Converting back to an image does not depend on the region. */
  @Override
  public BufferedImage toBufferedImage(int[][] image) {
    return inner.toBufferedImage(image);
  }
}
