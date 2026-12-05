package io.github.nadia5129.centroidfinder;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;

public class SpeedDirectionCalculatorTest {

    //Runs the calculator on the given CSV text and returns what it wrote
    private String run(String csv) throws IOException {
        StringWriter output = new StringWriter();
        new SpeedDirectionCalculator().addSpeedAndDirection(new StringReader(csv), output);
        return output.toString();
    }

    // ----- addSpeedAndDirection -----

    // First row has no row before it -> speed and direction are -1
    @Test
    void addSpeedAndDirection_firstRow_writesMissing() throws IOException {
        // Arrange
        String csv = "0.000,10,20\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals("0.000,10,20,-1.0,-1.0\n", result);
    }

    // Moving 10 pixels right in 0.5 seconds -> 20 pixels per second, direction 0
    @Test
    void addSpeedAndDirection_movingRight_writesSpeedAndZeroDegrees() throws IOException {
        // Arrange
        String csv = "0.000,10,20\n0.500,20,20\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals("0.000,10,20,-1.0,-1.0\n0.500,20,20,20.0,0.0\n", result);
    }

    // A 3-4-5 triangle: 5 pixels in 1 second -> speed 5
    @Test
    void addSpeedAndDirection_diagonalMove_usesPythagoras() throws IOException {
        // Arrange (moves right 3 and up 4; up means y gets smaller)
        String csv = "0.000,0,10\n1.000,3,6\n";

        // Act
        String result = run(csv);

        // Assert (atan2(4, 3) is about 53.1 degrees)
        assertEquals("0.000,0,10,-1.0,-1.0\n1.000,3,6,5.0,53.1\n", result);
    }

    // Object missing in the middle -> no speed on the missing row or the row right after it
    @Test
    void addSpeedAndDirection_gap_writesMissingAcrossGap() throws IOException {
        // Arrange
        String csv = "0.000,10,10\n1.000,-1,-1\n2.000,20,10\n3.000,30,10\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals(
            "0.000,10,10,-1.0,-1.0\n"
            + "1.000,-1,-1,-1.0,-1.0\n"
            + "2.000,20,10,-1.0,-1.0\n"
            + "3.000,30,10,10.0,0.0\n",
            result);
    }

    // Object didn't move -> speed 0 and no direction
    @Test
    void addSpeedAndDirection_notMoving_writesZeroSpeedAndMissingDirection() throws IOException {
        // Arrange
        String csv = "0.000,5,5\n1.000,5,5\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals("0.000,5,5,-1.0,-1.0\n1.000,5,5,0.0,-1.0\n", result);
    }

    // Two rows with the same time -> can't divide by zero, so -1
    @Test
    void addSpeedAndDirection_sameSeconds_writesMissing() throws IOException {
        // Arrange
        String csv = "1.000,0,0\n1.000,10,0\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals("1.000,0,0,-1.0,-1.0\n1.000,10,0,-1.0,-1.0\n", result);
    }

    // Blank lines (like an extra one at the end) are skipped
    @Test
    void addSpeedAndDirection_blankLines_skipsThem() throws IOException {
        // Arrange
        String csv = "0.000,0,0\n\n1.000,2,0\n\n";

        // Act
        String result = run(csv);

        // Assert
        assertEquals("0.000,0,0,-1.0,-1.0\n1.000,2,0,2.0,0.0\n", result);
    }

    // Empty input -> empty output
    @Test
    void addSpeedAndDirection_emptyInput_writesNothing() throws IOException {
        // Act
        String result = run("");

        // Assert
        assertEquals("", result);
    }

    // A row with the wrong number of columns -> IOException
    @Test
    void addSpeedAndDirection_wrongColumnCount_throwsIOException() {
        assertThrows(IOException.class, () -> run("0.000,10\n"));
    }

    // A row with words instead of numbers -> IOException
    @Test
    void addSpeedAndDirection_notNumbers_throwsIOException() {
        assertThrows(IOException.class, () -> run("seconds,x,y\n"));
    }

    // ----- direction -----

    // Moving up on the screen (y gets smaller) -> 90 degrees
    @Test
    void direction_movingUp_returns90() {
        // Act
        double result = SpeedDirectionCalculator.direction(new Coordinate(5, 10), new Coordinate(5, 0));

        // Assert
        assertEquals(90.0, result, 0.001);
    }

    // Moving left -> 180 degrees
    @Test
    void direction_movingLeft_returns180() {
        // Act
        double result = SpeedDirectionCalculator.direction(new Coordinate(10, 5), new Coordinate(0, 5));

        // Assert
        assertEquals(180.0, result, 0.001);
    }

    // Moving down on the screen (y gets bigger) -> 270 degrees, not -90
    @Test
    void direction_movingDown_returns270() {
        // Act
        double result = SpeedDirectionCalculator.direction(new Coordinate(5, 0), new Coordinate(5, 10));

        // Assert
        assertEquals(270.0, result, 0.001);
    }

    // ----- speed -----

    // No previous row -> MISSING
    @Test
    void speed_noPrevious_returnsMissing() {
        // Act
        double result = SpeedDirectionCalculator.speed(null, 0, new Coordinate(1, 1), 1.0);

        // Assert
        assertEquals(SpeedDirectionCalculator.MISSING, result);
    }

    // Time went backwards -> MISSING
    @Test
    void speed_timeGoesBackwards_returnsMissing() {
        // Act
        double result = SpeedDirectionCalculator.speed(new Coordinate(0, 0), 2.0, new Coordinate(10, 0), 1.0);

        // Assert
        assertEquals(SpeedDirectionCalculator.MISSING, result);
    }
}
