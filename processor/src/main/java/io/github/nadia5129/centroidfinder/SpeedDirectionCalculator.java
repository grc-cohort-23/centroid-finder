package io.github.nadia5129.centroidfinder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.Locale;

/**
 * Adds speed and direction to the results of the video processor.
 *
 * It reads rows of:   seconds,x,y
 * and writes rows of: seconds,x,y,speed,direction
 *
 * - speed is in pixels per second, from the previous row to this row
 * - direction is in degrees: 0 = right, 90 = up, 180 = left, 270 = down
 *   (y grows downward in an image, so we flip it to make 90 mean "up on the screen")
 * - speed and direction are -1 when they can't be worked out: on the first row,
 *   when the object is missing (x,y is -1,-1) in this row or the row before,
 *   or when the time didn't move forward
 * - direction is also -1 when the object didn't move (speed 0), because it has no direction
 */
public class SpeedDirectionCalculator {

    //Written when there is no speed or direction (matches the -1,-1 used for a missing object)
    static final double MISSING = -1;

    //Reads every seconds,x,y row from input and writes it to output with speed and direction added
    public void addSpeedAndDirection(Reader input, Writer output) throws IOException {
        BufferedReader reader = new BufferedReader(input);
        PrintWriter writer = new PrintWriter(output);

        //the row before this one (null before the first row)
        Coordinate previous = null;
        double previousSeconds = 0;

        String line;
        while ((line = reader.readLine()) != null) {
            //skip empty lines, like one at the end of the file
            if (line.isBlank()) {
                continue;
            }

            String[] parts = line.split(",");
            if (parts.length != 3) {
                throw new IOException("expected seconds,x,y but got: " + line);
            }

            double seconds;
            Coordinate current;
            try {
                seconds = Double.parseDouble(parts[0].trim());
                current = new Coordinate(Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
            } catch (NumberFormatException e) {
                throw new IOException("row is not numbers: " + line, e);
            }

            double speed = speed(previous, previousSeconds, current, seconds);
            //no speed means no direction; speed 0 means the object didn't move, so no direction either
            double direction = (speed > 0) ? direction(previous, current) : MISSING;

            //Locale.US makes sure the decimal point is a "."
            writer.printf(Locale.US, "%.3f,%d,%d,%.1f,%.1f\n",
                seconds, current.x(), current.y(), speed, direction);

            previous = current;
            previousSeconds = seconds;
        }
        //push everything out to the Writer (the caller closes it)
        writer.flush();
    }

    //Pixels per second from previous to current, or MISSING if it can't be worked out
    static double speed(Coordinate previous, double previousSeconds, Coordinate current, double seconds) {
        if (previous == null || isMissing(previous) || isMissing(current)) {
            return MISSING;
        }
        double timePassed = seconds - previousSeconds;
        //avoid dividing by zero (or going back in time)
        if (timePassed <= 0) {
            return MISSING;
        }
        int dx = current.x() - previous.x();
        int dy = current.y() - previous.y();
        //distance with the Pythagorean theorem, divided by time
        return Math.sqrt(dx * dx + dy * dy) / timePassed;
    }

    //Direction from previous to current in degrees: 0 = right, 90 = up, 180 = left, 270 = down
    static double direction(Coordinate previous, Coordinate current) {
        int dx = current.x() - previous.x();
        //minus, because y grows downward in an image but we want 90 to mean up
        int dy = -(current.y() - previous.y());
        //atan2 gives the angle from -180 to 180 degrees
        double degrees = Math.toDegrees(Math.atan2(dy, dx));
        //turn -90 into 270, etc., so the answer is always 0 to 360
        if (degrees < 0) {
            degrees += 360;
        }
        return degrees;
    }

    //The video processor writes -1,-1 when the object wasn't found in a frame
    private static boolean isMissing(Coordinate point) {
        return point.x() == -1 && point.y() == -1;
    }
}
