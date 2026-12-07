package io.github.nadia5129.centroidfinder;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import org.junit.jupiter.api.Test;

public class MultiObjectCsvMergerTest {

    //Runs the merger on two CSV texts (object 1 and object 2) and returns what it wrote
    private String run(String firstCsv, String secondCsv) throws IOException {
        StringWriter output = new StringWriter();
        new MultiObjectCsvMerger().merge(
            List.of(new StringReader(firstCsv), new StringReader(secondCsv)), output);
        return output.toString();
    }

    // ----- merge -----

    // Two rows from each input -> 4 rows, sorted by time, object 1 before object 2
    @Test
    void merge_twoInputs_writesRowsInOrderWithIds() throws IOException {
        // Arrange
        String first = "0.000,1,2\n0.042,3,4\n";
        String second = "0.000,5,6\n0.042,7,8\n";

        // Act
        String result = run(first, second);

        // Assert
        assertEquals(
            "0.000,1,1,2\n"
            + "0.000,2,5,6\n"
            + "0.042,1,3,4\n"
            + "0.042,2,7,8\n",
            result);
    }

    // Object not found (-1,-1) -> copied as is
    @Test
    void merge_missingObject_copiesMinusOne() throws IOException {
        // Arrange
        String first = "0.000,-1,-1\n";
        String second = "0.000,5,6\n";

        // Act
        String result = run(first, second);

        // Assert
        assertEquals("0.000,1,-1,-1\n0.000,2,5,6\n", result);
    }

    // Empty lines (like one at the end of the file) are skipped
    @Test
    void merge_blankLines_areSkipped() throws IOException {
        // Arrange
        String first = "0.000,1,2\n\n";
        String second = "\n0.000,5,6\n";

        // Act
        String result = run(first, second);

        // Assert
        assertEquals("0.000,1,1,2\n0.000,2,5,6\n", result);
    }

    // Inputs with different row counts can't be lined up frame by frame -> IOException
    @Test
    void merge_differentRowCounts_throwsIOException() {
        // Arrange
        String first = "0.000,1,2\n0.042,3,4\n";
        String second = "0.000,5,6\n";

        // Act + Assert
        assertThrows(IOException.class, () -> run(first, second));
    }

    // A row without seconds,x,y -> IOException
    @Test
    void merge_rowWithoutThreeColumns_throwsIOException() {
        // Arrange
        String first = "0.000,1\n";
        String second = "0.000,5,6\n";

        // Act + Assert
        assertThrows(IOException.class, () -> run(first, second));
    }

    // Nothing in, nothing out
    @Test
    void merge_emptyInputs_writesNothing() throws IOException {
        // Arrange
        String first = "";
        String second = "";

        // Act
        String result = run(first, second);

        // Assert
        assertEquals("", result);
    }
}
