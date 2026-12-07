import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for RegionImageBinarizer.
 *
 * A fake inner binarizer returns an array the test chooses, so these tests
 * check only the region logic, not color matching.
 */
public class RegionImageBinarizerTest {

  /** Returns a copy of a fixed array and remembers the image it was given. */
  private static class FakeBinarizer implements ImageBinarizer {
    private final int[][] array;
    BufferedImage receivedImage;
    int[][] receivedArray;

    FakeBinarizer(int[][] array) {
      this.array = array;
    }

    @Override
    public int[][] toBinaryArray(BufferedImage image) {
      receivedImage = image;
      return array;
    }

    @Override
    public BufferedImage toBufferedImage(int[][] image) {
      receivedArray = image;
      return new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
    }
  }

  private static int[][] allOnes(int height, int width) {
    int[][] a = new int[height][width];
    for (int[] row : a) {
      java.util.Arrays.fill(row, 1);
    }
    return a;
  }

  private static final BufferedImage IMAGE = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);

  @Test
  void keepsOnlyPixelsInsideTheRegion() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(3, 4));
    // Columns 1..2, rows 0..1.
    RegionImageBinarizer binarizer = new RegionImageBinarizer(fake, new Region(1, 0, 2, 2));

    int[][] expected = {
        {0, 1, 1, 0},
        {0, 1, 1, 0},
        {0, 0, 0, 0},
    };
    assertArrayEquals(expected, binarizer.toBinaryArray(IMAGE));
  }

  @Test
  void keepsZerosInsideTheRegionAsZeros() {
    int[][] input = {
        {1, 0, 1},
        {0, 1, 0},
    };
    FakeBinarizer fake = new FakeBinarizer(input);
    RegionImageBinarizer binarizer = new RegionImageBinarizer(fake, new Region(0, 0, 3, 2));

    int[][] expected = {
        {1, 0, 1},
        {0, 1, 0},
    };
    assertArrayEquals(expected, binarizer.toBinaryArray(IMAGE));
  }

  @Test
  void regionPastTheEdgeOnlyUsesTheOverlap() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(3, 4));
    RegionImageBinarizer binarizer = new RegionImageBinarizer(fake, new Region(2, 1, 100, 100));

    int[][] expected = {
        {0, 0, 0, 0},
        {0, 0, 1, 1},
        {0, 0, 1, 1},
    };
    assertArrayEquals(expected, binarizer.toBinaryArray(IMAGE));
  }

  @Test
  void regionFullyOutsideTheImageGivesAllBlack() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(3, 4));
    RegionImageBinarizer binarizer = new RegionImageBinarizer(fake, new Region(50, 50, 10, 10));

    assertArrayEquals(new int[3][4], binarizer.toBinaryArray(IMAGE));
  }

  @Test
  void keepsTheFullImageSize() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(3, 4));
    int[][] result = new RegionImageBinarizer(fake, new Region(0, 0, 1, 1)).toBinaryArray(IMAGE);

    assertEquals(3, result.length);
    assertEquals(4, result[0].length);
  }

  @Test
  void doesNotChangeTheInnerBinarizersArray() {
    int[][] input = allOnes(3, 4);
    FakeBinarizer fake = new FakeBinarizer(input);
    new RegionImageBinarizer(fake, new Region(0, 0, 1, 1)).toBinaryArray(IMAGE);

    assertArrayEquals(allOnes(3, 4), input);
  }

  @Test
  void passesTheImageToTheInnerBinarizer() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(3, 4));
    new RegionImageBinarizer(fake, new Region(0, 0, 1, 1)).toBinaryArray(IMAGE);

    assertSame(IMAGE, fake.receivedImage);
  }

  @Test
  void toBufferedImageIsDelegated() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(1, 1));
    int[][] array = {{1}};
    new RegionImageBinarizer(fake, new Region(0, 0, 1, 1)).toBufferedImage(array);

    assertSame(array, fake.receivedArray);
  }

  @Test
  void rejectsNulls() {
    FakeBinarizer fake = new FakeBinarizer(allOnes(1, 1));
    assertThrows(NullPointerException.class, () -> new RegionImageBinarizer(null, new Region(0, 0, 1, 1)));
    assertThrows(NullPointerException.class, () -> new RegionImageBinarizer(fake, null));
  }

  /**
   * End to end with the real classes: a bright patch outside the region is
   * bigger than the one inside, but only the inside one is found.
   */
  @Test
  void largestGroupIsFoundOnlyInsideTheRegion() {
    BufferedImage image = new BufferedImage(10, 4, BufferedImage.TYPE_INT_RGB);
    // Big red patch at columns 0..3 (16 pixels), outside the region.
    for (int y = 0; y < 4; y++) {
      for (int x = 0; x < 4; x++) {
        image.setRGB(x, y, 0xFF0000);
      }
    }
    // Small red patch at columns 7..8, rows 1..2 (4 pixels), inside the region.
    for (int y = 1; y <= 2; y++) {
      for (int x = 7; x <= 8; x++) {
        image.setRGB(x, y, 0xFF0000);
      }
    }

    ImageBinarizer distance = new DistanceImageBinarizer(new EuclideanColorDistance(), 0xFF0000, 10);
    ImageBinarizer regional = new RegionImageBinarizer(distance, new Region(6, 0, 4, 4));
    ImageGroupFinder finder = new BinarizingImageGroupFinder(regional, new DfsBinaryGroupFinder());

    List<Group> groups = finder.findConnectedGroups(image);

    assertEquals(1, groups.size());
    assertEquals(4, groups.get(0).size());
    // Centroid in full-image coordinates: x = (7+8+7+8)/4 = 7, y = (1+1+2+2)/4 = 1.
    assertEquals(new Coordinate(7, 1), groups.get(0).centroid());
  }
}
