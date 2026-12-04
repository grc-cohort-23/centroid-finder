import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ArgumentParser#parseTrackingArguments(String[])}: the named flags of
 * {@link TrackingApp}, with no video, files or exit codes involved.
 */
public class TrackingArgumentsTest {

    private static final String[] VALID = {
        "--input", "in.mp4", "--output", "out.tracks.csv", "--summary", "out.summary.json",
        "--color", "FF0000", "--threshold", "100"};

    private static ArgumentParser.Problem problemFor(String... args) {
        return assertThrows(ArgumentParser.ArgumentException.class,
                () -> ArgumentParser.parseTrackingArguments(args)).getProblem();
    }

    // The required flags are read, and mode and fps take their defaults
    @Test
    void validFlags_areParsedWithDefaults() throws ArgumentParser.ArgumentException {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(VALID);

        assertEquals(new ArgumentParser.TrackingArguments(
                "color", "in.mp4", "out.tracks.csv", "out.summary.json", 0xFF0000, 100, 10.0), arguments);
    }

    // Flags can come in any order, and mode and fps can be given
    @Test
    void flagsInAnyOrder_withModeAndFps() throws ArgumentParser.ArgumentException {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(new String[] {
            "--fps", "2.5", "--threshold", "7", "--color", "00ff7f", "--mode", "color",
            "--summary", "s.json", "--output", "o.csv", "--input", "v.mp4"});

        assertEquals(2.5, arguments.fps());
        assertEquals(7, arguments.threshold());
        assertEquals(0x00ff7f, arguments.targetColor());
        assertEquals("v.mp4", arguments.inputVideoPath());
    }

    // Missing, unknown, repeated and valueless flags are usage mistakes
    @Test
    void badFlagUsage_isBadUsage() {
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor());
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor("--input", "in.mp4"));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor("--bogus", "1"));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor("--input"));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(
                "--input", "a.mp4", "--input", "b.mp4", "--output", "o", "--summary", "s",
                "--color", "FF0000", "--threshold", "1"));
    }

    // Only the color mode exists so far, and it needs its color and threshold
    @Test
    void unknownMode_orMissingColorSettings_isBadUsage() {
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(
                "--input", "i", "--output", "o", "--summary", "s", "--mode", "faces"));
        assertEquals(ArgumentParser.Problem.BAD_USAGE, problemFor(
                "--input", "i", "--output", "o", "--summary", "s", "--color", "FF0000"));
    }

    // A bad value gets the same problem the positional arguments report
    @Test
    void badValues_reportTheMatchingProblem() {
        assertEquals(ArgumentParser.Problem.BAD_COLOR, problemFor(
                "--input", "i", "--output", "o", "--summary", "s", "--color", "red", "--threshold", "1"));
        assertEquals(ArgumentParser.Problem.BAD_THRESHOLD, problemFor(
                "--input", "i", "--output", "o", "--summary", "s", "--color", "FF0000", "--threshold", "x"));
        for (String badFps : new String[] {"0", "-1", "abc", "NaN", "Infinity"}) {
            assertEquals(ArgumentParser.Problem.BAD_FPS, problemFor(
                    "--input", "i", "--output", "o", "--summary", "s", "--color", "FF0000",
                    "--threshold", "1", "--fps", badFps), "for --fps " + badFps);
        }
    }

    // The usage line is part of the message, so a person knows what to type
    @Test
    void usageMessage_listsTheFlags() {
        String message = assertThrows(ArgumentParser.ArgumentException.class,
                () -> ArgumentParser.parseTrackingArguments(new String[] {})).getMessage();

        assertTrue(message.contains("--input"), message);
        assertTrue(message.contains("--summary"), message);
    }
}
