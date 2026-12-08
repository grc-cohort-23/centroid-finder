import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class KalmanBoxTest {

    private static Box box(int x, int y, int w, int h) {
        return new Box(x, y, w, h);
    }

    // After construction the predicted box should equal the initial box (no prediction yet)
    @Test
    void initialPredictedBoxMatchesInput() {
        Box b = box(10, 20, 50, 30);
        KalmanBox k = new KalmanBox(b);
        Box predicted = k.predictedBox();
        assertEquals(b.width(),  predicted.width());
        assertEquals(b.height(), predicted.height());
        // center should round back to the input center
        int cx = b.x() + b.width()  / 2;
        int cy = b.y() + b.height() / 2;
        assertTrue(Math.abs((predicted.x() + predicted.width()  / 2) - cx) <= 1);
        assertTrue(Math.abs((predicted.y() + predicted.height() / 2) - cy) <= 1);
    }

    // After one predict with no prior velocity the box should be very close to its start
    @Test
    void predictWithZeroVelocityKeepsBoxNearStart() {
        Box b = box(100, 200, 60, 40);
        KalmanBox k = new KalmanBox(b);
        k.predict();
        Box predicted = k.predictedBox();
        int cx = b.x() + b.width()  / 2;
        int cy = b.y() + b.height() / 2;
        assertTrue(Math.abs((predicted.x() + predicted.width()  / 2) - cx) <= 2);
        assertTrue(Math.abs((predicted.y() + predicted.height() / 2) - cy) <= 2);
    }

    // After several matched observations the filter converges toward the true position
    @Test
    void convergesOnRepeatedUpdates() {
        KalmanBox k = new KalmanBox(box(0, 0, 50, 50));
        Box truth = box(200, 100, 50, 50);
        for (int i = 0; i < 10; i++) {
            k.predict();
            k.update(truth);
        }
        Box predicted = k.predictedBox();
        int trueCx = truth.x() + truth.width()  / 2;
        int trueCy = truth.y() + truth.height() / 2;
        assertTrue(Math.abs((predicted.x() + predicted.width()  / 2) - trueCx) <= 5,
                "cx should converge within 5 px");
        assertTrue(Math.abs((predicted.y() + predicted.height() / 2) - trueCy) <= 5,
                "cy should converge within 5 px");
    }

    // After learning a constant velocity the prediction should extrapolate forward
    @Test
    void learnsConstantVelocityAndExtrapolates() {
        KalmanBox k = new KalmanBox(box(0, 0, 20, 20));
        // feed 8 frames moving +10 px per frame horizontally
        for (int i = 1; i <= 8; i++) {
            k.predict();
            k.update(box(i * 10, 0, 20, 20));
        }
        k.predict(); // predict frame 9 without an update
        Box pred = k.predictedBox();
        int predCx = pred.x() + pred.width() / 2;
        // expected center x ≈ 90 (9 * 10)
        assertTrue(predCx > 70 && predCx < 110, "predicted cx should be near 90, got " + predCx);
    }

    // The box dimensions must stay at least 1×1 regardless of the state
    @Test
    void predictedBoxDimensionsAreAtLeastOne() {
        KalmanBox k = new KalmanBox(box(5, 5, 1, 1));
        for (int i = 0; i < 20; i++) k.predict();
        Box b = k.predictedBox();
        assertTrue(b.width()  >= 1);
        assertTrue(b.height() >= 1);
    }
}
