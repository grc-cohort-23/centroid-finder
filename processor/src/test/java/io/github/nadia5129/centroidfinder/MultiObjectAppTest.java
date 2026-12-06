package io.github.nadia5129.centroidfinder;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class MultiObjectAppTest {

    // Two real input files -> one merged file with ids 1 and 2
    // @TempDir gives us a temporary folder that JUnit deletes after the test
    @Test
    void merge_twoValidFiles_writesMergedFile(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path first = tempDir.resolve("color1.csv");
        Path second = tempDir.resolve("color2.csv");
        Path output = tempDir.resolve("both.csv");
        Files.writeString(first, "0.000,1,2\n0.042,3,4\n");
        Files.writeString(second, "0.000,5,6\n0.042,-1,-1\n");

        // Act
        MultiObjectApp.merge(output.toString(), List.of(first.toString(), second.toString()));

        // Assert
        assertEquals(
            "0.000,1,1,2\n"
            + "0.000,2,5,6\n"
            + "0.042,1,3,4\n"
            + "0.042,2,-1,-1\n",
            Files.readString(output));
    }

    // One input file doesn't exist -> IOException
    @Test
    void merge_missingInputFile_throwsIOException(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path first = tempDir.resolve("color1.csv");
        Files.writeString(first, "0.000,1,2\n");
        String missing = tempDir.resolve("no_such_file.csv").toString();
        String output = tempDir.resolve("both.csv").toString();

        // Act + Assert
        assertThrows(IOException.class,
            () -> MultiObjectApp.merge(output, List.of(first.toString(), missing)));
    }

    // Output is the same file as an input -> IOException, and the input is left alone
    @Test
    void merge_outputSameAsInput_throwsIOException(@TempDir Path tempDir) throws IOException {
        // Arrange
        Path first = tempDir.resolve("color1.csv");
        Path second = tempDir.resolve("color2.csv");
        Files.writeString(first, "0.000,1,2\n");
        Files.writeString(second, "0.000,5,6\n");

        // Act + Assert
        assertThrows(IOException.class,
            () -> MultiObjectApp.merge(first.toString(), List.of(first.toString(), second.toString())));
        assertEquals("0.000,1,2\n", Files.readString(first));
    }
}
