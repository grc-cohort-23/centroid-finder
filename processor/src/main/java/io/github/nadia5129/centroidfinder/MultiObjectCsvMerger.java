package io.github.nadia5129.centroidfinder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/**
 * Combines one seconds,x,y CSV per object into one seconds,id,x,y CSV.
 * The first input is object 1, the second is object 2, and so on.
 *
 * All inputs come from the same video, so row 1 of each input is the same frame,
 * row 2 is the next frame, and so on. That's why they must all have the same number of rows.
 *
 * The output has one row per frame per object, sorted by time,
 * with object 1 before object 2 at the same time:
 *   0.000,1,217,424
 *   0.000,2,640,310
 * A -1,-1 row (object not found) is copied as it is.
 */
public class MultiObjectCsvMerger {

    //Reads every input, then writes one row per frame per object
    public void merge(List<Reader> inputs, Writer output) throws IOException {
        //read everything first, so a bad input never leaves half a file behind
        List<List<String>> rowsPerObject = new ArrayList<>();
        for (Reader input : inputs) {
            rowsPerObject.add(readRows(input));
        }

        //every input must have one row per frame, so the row counts must match
        int rowCount = rowsPerObject.isEmpty() ? 0 : rowsPerObject.get(0).size();
        for (List<String> rows : rowsPerObject) {
            if (rows.size() != rowCount) {
                throw new IOException("inputs have different numbers of rows: "
                    + rowCount + " and " + rows.size());
            }
        }

        PrintWriter writer = new PrintWriter(output);
        //outer loop = frames, inner loop = objects, so object 1 comes before object 2 at each time
        for (int row = 0; row < rowCount; row++) {
            for (int index = 0; index < rowsPerObject.size(); index++) {
                String line = rowsPerObject.get(index).get(row);
                String[] parts = line.split(",");
                if (parts.length != 3) {
                    throw new IOException("expected seconds,x,y but got: " + line);
                }
                //ids start at 1, not 0
                int id = index + 1;
                //the text is copied as is, so seconds keep their 3 decimals
                writer.print(parts[0].trim() + "," + id + "," + parts[1].trim() + "," + parts[2].trim() + "\n");
            }
        }
        //push everything out to the Writer (the caller closes it)
        writer.flush();
    }

    //Reads all the lines of one input, skipping empty lines (like one at the end of the file)
    private List<String> readRows(Reader input) throws IOException {
        BufferedReader reader = new BufferedReader(input);
        List<String> rows = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.isBlank()) {
                rows.add(line);
            }
        }
        return rows;
    }
}
