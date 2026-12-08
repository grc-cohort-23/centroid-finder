import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link CocoClasses}. The ids that matter most are the ones the model itself reported on a
 * test photo: 17 for cats, 75 for remotes and 63 for a couch.
 */
public class CocoClassesTest {

    @Test
    void hasTheEightyCocoClasses() {
        List<String> names = CocoClasses.names();

        assertEquals(80, names.size());
        assertEquals("person", names.get(0));
        assertEquals("toothbrush", names.get(79));
    }

    @Test
    void usesTheOriginalCategoryIdsWithTheirGaps() {
        assertEquals("person", CocoClasses.nameOf(1));
        assertEquals("cat", CocoClasses.nameOf(17));
        assertEquals("couch", CocoClasses.nameOf(63));
        assertEquals("remote", CocoClasses.nameOf(75));
        assertEquals("toothbrush", CocoClasses.nameOf(90));
        for (int gap : new int[] {0, 12, 26, 29, 30, 45, 66, 68, 69, 71, 83, 91}) {
            assertNull(CocoClasses.nameOf(gap), "id " + gap + " is not a class");
        }
    }

    @Test
    void findsAClassByNameIgnoringCaseUnderscoresAndHyphens() {
        assertEquals(17, CocoClasses.idOf("cat"));
        assertEquals(17, CocoClasses.idOf("  Cat "));
        assertEquals(10, CocoClasses.idOf("traffic light"));
        assertEquals(10, CocoClasses.idOf("Traffic_Light"));
        assertEquals(10, CocoClasses.idOf("traffic-light"));
        assertEquals(-1, CocoClasses.idOf("unicorn"));
    }

    @Test
    void everyNameFindsItsOwnId() {
        for (String name : CocoClasses.names()) {
            int id = CocoClasses.idOf(name);
            assertTrue(id > 0 && id < CocoClasses.COLUMNS, name);
            assertEquals(name, CocoClasses.nameOf(id));
        }
    }
}
