import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ArgumentParser}: reading and checking the command-line arguments, with no
 * video, files or exit codes involved. VideoSummaryAppTest checks the same cases end to end
 * through {@link VideoSummaryApp#run(String[])}.
 */
public class ArgumentParserTest {

    // The four arguments in the documented order: input video, output CSV, color, threshold
    private static ArgumentParser.VideoArguments parse(String... args) throws ArgumentParser.ArgumentException {
        return ArgumentParser.parseVideoArguments(args);
    }

    // ---- parseTargetColor ----

    // A valid RRGGBB hex string parses into the matching 24-bit integer
    @Test
    void parseTargetColor_validHex_returnsExpectedInt() {
        assertEquals(0xFF0000, ArgumentParser.parseTargetColor("FF0000"));
        assertEquals(0x000000, ArgumentParser.parseTargetColor("000000"));
        assertEquals(0xFFFFFF, ArgumentParser.parseTargetColor("FFFFFF"));
    }

    // Lowercase hex digits are accepted too
    @Test
    void parseTargetColor_lowercaseHex_returnsExpectedInt() {
        assertEquals(0x00ff7f, ArgumentParser.parseTargetColor("00ff7f"));
    }

    // Strings that Integer.parseInt would accept, or that are not hex, are not RRGGBB colors
    @Test
    void parseTargetColor_notExactlySixHexDigits_throwsNumberFormatException() {
        for (String bad : new String[] {"ZZZZZZ", "FFF", "FF00000", "-1", "+FFFFF", "#FF0000", " FF0000", "", "0xFF00"}) {
            assertThrows(NumberFormatException.class, () -> ArgumentParser.parseTargetColor(bad), "for \"" + bad + "\"");
        }
    }

    // A missing color is reported the same way as a wrong one
    @Test
    void parseTargetColor_null_throwsNumberFormatException() {
        assertThrows(NumberFormatException.class, () -> ArgumentParser.parseTargetColor(null));
    }

    // ---- parseThreshold ----

    // A valid integer string parses into the matching threshold
    @Test
    void parseThreshold_validInteger_returnsExpectedInt() {
        assertEquals(164, ArgumentParser.parseThreshold("164"));
        assertEquals(0, ArgumentParser.parseThreshold("0"));
    }

    // Anything that is not a whole number is rejected
    @Test
    void parseThreshold_notAnInteger_throwsNumberFormatException() {
        for (String bad : new String[] {"not-a-number", "1.5", "", " 5", "5 ", "1e3"}) {
            assertThrows(NumberFormatException.class, () -> ArgumentParser.parseThreshold(bad), "for \"" + bad + "\"");
        }
    }

    // ---- parseVideoArguments ----

    // Valid arguments become a VideoArguments in the documented order, color already parsed
    @Test
    void parseVideoArguments_validArguments_returnsThemInOrder() throws ArgumentParser.ArgumentException {
        ArgumentParser.VideoArguments arguments = parse("in.mp4", "out.csv", "FF0000", "100");

        assertEquals("in.mp4", arguments.inputVideoPath());
        assertEquals("out.csv", arguments.outputCsvPath());
        assertEquals(0xFF0000, arguments.targetColor());
        assertEquals(100, arguments.threshold());
    }

    // Anything other than exactly four arguments is a usage error that shows the usage line
    @Test
    void parseVideoArguments_wrongCount_reportsUsage() {
        for (String[] args : new String[][] {
                {}, {"one"}, {"a", "b", "c"}, {"a", "b", "c", "d", "e"}}) {
            ArgumentParser.ArgumentException error =
                    assertThrows(ArgumentParser.ArgumentException.class, () -> ArgumentParser.parseVideoArguments(args));

            assertEquals(ArgumentParser.Problem.WRONG_ARGUMENT_COUNT, error.getProblem());
            assertTrue(error.getMessage().startsWith("Usage:"), error.getMessage());
            assertTrue(error.getMessage().contains("<input_video> <output_csv> <hex_target_color> <threshold>"));
        }
    }

    // A threshold that is not an integer is reported with the exact message the server shows users
    @Test
    void parseVideoArguments_badThreshold_reportsBadThreshold() {
        ArgumentParser.ArgumentException error = assertThrows(
                ArgumentParser.ArgumentException.class, () -> parse("in.mp4", "out.csv", "FF0000", "abc"));

        assertEquals(ArgumentParser.Problem.BAD_THRESHOLD, error.getProblem());
        assertEquals("Threshold must be an integer.", error.getMessage());
    }

    // A color that is not RRGGBB is reported with the exact message the server shows users
    @Test
    void parseVideoArguments_badColor_reportsBadColor() {
        ArgumentParser.ArgumentException error = assertThrows(
                ArgumentParser.ArgumentException.class, () -> parse("in.mp4", "out.csv", "ZZZZZZ", "100"));

        assertEquals(ArgumentParser.Problem.BAD_COLOR, error.getProblem());
        assertEquals("Invalid hex target color. Please provide a color in RRGGBB format.", error.getMessage());
    }

    // When both are wrong the threshold is reported first, as VideoSummaryApp always did
    @Test
    void parseVideoArguments_badThresholdAndBadColor_reportsThresholdFirst() {
        ArgumentParser.ArgumentException error = assertThrows(
                ArgumentParser.ArgumentException.class, () -> parse("in.mp4", "out.csv", "ZZZZZZ", "abc"));

        assertEquals(ArgumentParser.Problem.BAD_THRESHOLD, error.getProblem());
    }

    // The argument count is checked before anything else, even when the values would be bad
    @Test
    void parseVideoArguments_wrongCountWinsOverBadValues() {
        ArgumentParser.ArgumentException error = assertThrows(
                ArgumentParser.ArgumentException.class, () -> parse("in.mp4", "ZZZZZZ", "abc"));

        assertEquals(ArgumentParser.Problem.WRONG_ARGUMENT_COUNT, error.getProblem());
    }

    // The paths are not checked here (VideoSummaryApp finds out when it opens or writes them)
    @Test
    void parseVideoArguments_doesNotCheckThatThePathsExist() throws ArgumentParser.ArgumentException {
        ArgumentParser.VideoArguments arguments = parse("/no/such/video.mp4", "/no/such/dir/out.csv", "00FF00", "5");

        assertEquals("/no/such/video.mp4", arguments.inputVideoPath());
    }
}
