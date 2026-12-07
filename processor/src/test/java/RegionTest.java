import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for Region. */
public class RegionTest {

  // ------------------------------------------------------------------
  // Constructor validation
  // ------------------------------------------------------------------

  @Test
  void acceptsAZeroOrigin() {
    Region r = new Region(0, 0, 1, 1);
    assertEquals(0, r.x());
    assertEquals(1, r.width());
  }

  @Test
  void rejectsNegativeXOrY() {
    assertThrows(IllegalArgumentException.class, () -> new Region(-1, 0, 5, 5));
    assertThrows(IllegalArgumentException.class, () -> new Region(0, -1, 5, 5));
  }

  @Test
  void rejectsZeroOrNegativeSize() {
    assertThrows(IllegalArgumentException.class, () -> new Region(0, 0, 0, 5));
    assertThrows(IllegalArgumentException.class, () -> new Region(0, 0, 5, 0));
    assertThrows(IllegalArgumentException.class, () -> new Region(0, 0, -3, 5));
  }

  // ------------------------------------------------------------------
  // contains
  // ------------------------------------------------------------------

  @Test
  void containsItsCornersButNotPastThem() {
    // Covers columns 2..4 and rows 3..4.
    Region r = new Region(2, 3, 3, 2);

    assertTrue(r.contains(2, 3)); // top-left
    assertTrue(r.contains(4, 4)); // bottom-right

    assertFalse(r.contains(1, 3)); // just left
    assertFalse(r.contains(5, 3)); // just right
    assertFalse(r.contains(2, 2)); // just above
    assertFalse(r.contains(2, 5)); // just below
  }

  @Test
  void containsDoesNotOverflowForHugeSizes() {
    Region r = new Region(10, 10, Integer.MAX_VALUE, Integer.MAX_VALUE);
    assertTrue(r.contains(1_000_000, 1_000_000));
    assertFalse(r.contains(9, 10));
  }

  // ------------------------------------------------------------------
  // parse
  // ------------------------------------------------------------------

  @Test
  void parsesFourNumbers() {
    assertEquals(new Region(40, 60, 300, 200), Region.parse("40,60,300,200"));
  }

  @Test
  void parseRejectsWrongShapes() {
    assertThrows(IllegalArgumentException.class, () -> Region.parse(null));
    assertThrows(IllegalArgumentException.class, () -> Region.parse(""));
    assertThrows(IllegalArgumentException.class, () -> Region.parse("1,2,3"));
    assertThrows(IllegalArgumentException.class, () -> Region.parse("1,2,3,4,5"));
    assertThrows(IllegalArgumentException.class, () -> Region.parse("1, 2, 3, 4"));
    assertThrows(IllegalArgumentException.class, () -> Region.parse("-1,2,3,4"));
    assertThrows(IllegalArgumentException.class, () -> Region.parse("a,b,c,d"));
  }

  @Test
  void parseRejectsZeroSize() {
    assertThrows(IllegalArgumentException.class, () -> Region.parse("0,0,0,10"));
  }

  @Test
  void parseRejectsNumbersTooLargeForAnInt() {
    assertThrows(IllegalArgumentException.class, () -> Region.parse("0,0,99999999999,10"));
  }
}
