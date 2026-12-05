package io.github.nadia5129.centroidfinder;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class SpeedDirectionAppTest {

    // A real input file -> the output file has speed and direction added
    // @TempDir gives us a temporary folder that JUnit deletes after the test
    @Test
    void convert_validFile_writesSpeedAndDirection(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path input = tempDir.resolve("input.csv");
        Path output = tempDir.resolve("output.csv");
        Files.writeString(input, "0.000,10,20\n0.500,20,20\n");

        // Act
        SpeedDirectionApp.convert(input.toString(), output.toString());

        // Assert
        assertEquals("0.000,10,20,-1.0,-1.0\n0.500,20,20,20.0,0.0\n", Files.readString(output));
    }

    // Input file doesn't exist -> IOException
    @Test
    void convert_missingInputFile_throwsIOException(@TempDir Path tempDir) {
        // Arrange
        String input = tempDir.resolve("no_such_file.csv").toString();
        String output = tempDir.resolve("output.csv").toString();

        // Act + Assert
        assertThrows(IOException.class, () -> SpeedDirectionApp.convert(input, output));
    }

    // Same file for input and output -> IOException, and the file is left alone
    @Test
    void convert_sameInputAndOutput_throwsIOException(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path file = tempDir.resolve("data.csv");
        Files.writeString(file, "0.000,10,20\n");

        // Act + Assert
        assertThrows(IOException.class, () -> SpeedDirectionApp.convert(file.toString(), file.toString()));
        assertEquals("0.000,10,20\n", Files.readString(file));
    }
}
