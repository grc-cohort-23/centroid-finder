import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Line} and {@link LineCounter}. The main line is {@code 60,119,60,0}: a vertical line
 * drawn from the bottom of a 120 pixel tall frame to the top, so its left-hand side is the screen's left
 * half and something moving to the right crosses it "left to right".
 */
public class LineCounterTest {

    private static final Line UP = new Line(60, 119, 60, 0);

    /** One track, in one frame, at a position. */
    private static FrameTracks frame(int index, Track... tracks) {
        return new FrameTracks(index, index / 10.0, List.of(tracks));
    }

    private static Track at(int id, String label, int x, int y) {
        return new Track(id, new Detection(label, 1.0, new Coordinate(x, y), 100));
    }

    /** Feeds one track's positions, one per frame, to a new counter. */
    private static LineCounter follow(Line line, String label, int[][] path) {
        LineCounter counter = new LineCounter(line);
        for (int i = 0; i < path.length; i++) {
            counter.onFrame(null, frame(i, at(1, label, path[i][0], path[i][1])));
        }
        return counter;
    }

    // ---- Line ----

    @Test
    void parseReadsFourWholeNumbersAndAsTextGivesThemBack() {
        Line line = Line.parse(" 60, 119 ,60,0");

        assertEquals(UP, line);
        assertEquals("60,119,60,0", line.asText());
    }

    @Test
    void parseRefusesAnythingElse() {
        for (String bad : new String[] {"", "1,2,3", "1,2,3,4,5", "a,b,c,d", "1.5,2,3,4", "5,5,5,5", "1,2,3,"}) {
            assertThrows(IllegalArgumentException.class, () -> Line.parse(bad), bad);
        }
    }

    @Test
    void sideIsNegativeOnTheLeftPositiveOnTheRightAndZeroOnTheLine() {
        assertTrue(UP.side(40, 50) < 0, "the screen's left half is on the left of a line pointing up");
        assertTrue(UP.side(80, 50) > 0);
        assertEquals(0.0, UP.side(60, 33));
        assertEquals(0.0, UP.side(60, 500), "the line goes on beyond its end points");
    }

    // ---- counting ----

    @Test
    void movingRightAcrossTheLineCountsLeftToRight() {
        LineCounter counter = follow(UP, "car", new int[][] {{40, 50}, {50, 50}, {70, 50}, {90, 50}});

        assertEquals(1, counter.leftToRight());
        assertEquals(0, counter.rightToLeft());
    }

    @Test
    void movingLeftAcrossTheLineCountsRightToLeft() {
        LineCounter counter = follow(UP, "car", new int[][] {{90, 50}, {70, 50}, {50, 50}});

        assertEquals(0, counter.leftToRight());
        assertEquals(1, counter.rightToLeft());
    }

    @Test
    void stayingOnOneSideCountsNothing() {
        LineCounter counter = follow(UP, "car", new int[][] {{10, 10}, {20, 60}, {30, 90}, {59, 20}});

        assertEquals(0, counter.leftToRight() + counter.rightToLeft());
    }

    @Test
    void aTrackThatIsOnlyEverSeenOnceCountsNothing() {
        LineCounter counter = follow(UP, "car", new int[][] {{80, 50}});

        assertEquals(0, counter.leftToRight() + counter.rightToLeft());
    }

    @Test
    void aCenterExactlyOnTheLineKeepsItsSideAndCountsWhenItLeaves() {
        LineCounter counter = follow(UP, "car", new int[][] {{40, 50}, {60, 50}, {80, 50}});

        assertEquals(1, counter.leftToRight());
        assertEquals(0, counter.rightToLeft());
    }

    @Test
    void aTrackThatTouchesTheLineAndGoesBackHasNotCrossed() {
        LineCounter counter = follow(UP, "car", new int[][] {{40, 50}, {60, 50}, {45, 50}});

        assertEquals(0, counter.leftToRight() + counter.rightToLeft());
    }

    @Test
    void aMoveThatPassesBesideTheEndOfAShortLineDoesNotCount() {
        Line shortLine = new Line(60, 80, 60, 40); // only covers y = 40 to 80
        LineCounter outside = follow(shortLine, "car", new int[][] {{40, 10}, {80, 10}});
        LineCounter inside = follow(shortLine, "car", new int[][] {{40, 60}, {80, 60}});

        assertEquals(0, outside.leftToRight() + outside.rightToLeft(), "went around the end");
        assertEquals(1, inside.leftToRight(), "went through the middle");
    }

    @Test
    void aDiagonalMoveThatCrossesWithinTheSegmentCounts() {
        Line diagonal = new Line(0, 0, 100, 100);
        LineCounter counter = follow(diagonal, "car", new int[][] {{80, 20}, {20, 80}});

        assertEquals(1, counter.leftToRight());
        assertEquals(0, counter.rightToLeft());
    }

    @Test
    void aTrackThatWobblesOverTheLineCountsEveryCrossingInItsOwnDirection() {
        LineCounter counter = follow(UP, "car", new int[][] {{40, 50}, {70, 50}, {50, 50}, {70, 50}});

        assertEquals(2, counter.leftToRight());
        assertEquals(1, counter.rightToLeft());
    }

    @Test
    void crossingsAreCountedUnderTheLabelOfTheTrackAndPerTrack() {
        LineCounter counter = new LineCounter(UP);
        counter.onFrame(null, frame(0, at(1, "car", 40, 30), at(2, "truck", 90, 60), at(3, "car", 20, 90)));
        counter.onFrame(null, frame(1, at(1, "car", 80, 30), at(2, "truck", 30, 60), at(3, "car", 30, 90)));

        LineCounter.Crossings result = counter.result();

        assertEquals(1, result.leftToRight());
        assertEquals(1, result.rightToLeft());
        assertArrayEquals(new int[] {1, 0}, result.byLabel().get("car"));
        assertArrayEquals(new int[] {0, 1}, result.byLabel().get("truck"));
        assertEquals(List.of("car", "truck"), List.copyOf(result.byLabel().keySet()), "labels come out in order");
    }

    @Test
    void theResultIsASnapshotThatLaterFramesDoNotChange() {
        LineCounter counter = follow(UP, "car", new int[][] {{40, 50}, {70, 50}});
        LineCounter.Crossings before = counter.result();

        counter.onFrame(null, frame(2, at(1, "car", 40, 50)));

        assertEquals(1, before.leftToRight());
        assertEquals(0, before.rightToLeft());
        assertEquals(1, counter.rightToLeft());
        assertArrayEquals(new int[] {1, 0}, before.byLabel().get("car"));
    }
}
