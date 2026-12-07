import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class BasketballDistanceTest {

    @Test
    public void testFirstCoordinate() {
        BasketballDistance tracker = new BasketballDistance();

        assertEquals(0.0,
                tracker.addCoordinate(new Coordinate(0, 0)), 0.001);
    }

    @Test
    public void testDistance() {
        BasketballDistance tracker = new BasketballDistance();

        tracker.addCoordinate(new Coordinate(0, 0));

        assertEquals(5.0,
                tracker.addCoordinate(new Coordinate(3, 4)), 0.001);
    }

    @Test
    public void testTotalDistance() {
        BasketballDistance tracker = new BasketballDistance();

        tracker.addCoordinate(new Coordinate(0, 0));
        tracker.addCoordinate(new Coordinate(3, 4));
        tracker.addCoordinate(new Coordinate(6, 8));

        assertEquals(10.0, tracker.getTotalDistance(), 0.001);
    }

    @Test
    public void testNoMovement() {
        BasketballDistance tracker = new BasketballDistance();

        tracker.addCoordinate(new Coordinate(5, 5));
        tracker.addCoordinate(new Coordinate(5, 5));

        assertEquals(0.0, tracker.getTotalDistance(), 0.001);
    }

    @Test
    public void testMissingDetection() {
        BasketballDistance tracker = new BasketballDistance();

        tracker.addCoordinate(new Coordinate(0, 0));
        tracker.addCoordinate(null);
        tracker.addCoordinate(new Coordinate(3, 4));

        assertEquals(0.0, tracker.getTotalDistance(), 0.001);
    }
}
