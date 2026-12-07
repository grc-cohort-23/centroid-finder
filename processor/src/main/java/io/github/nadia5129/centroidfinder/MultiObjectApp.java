package io.github.nadia5129.centroidfinder;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Combines one seconds,x,y CSV per object (made by VideoSummaryApp, one run per color)
 * into one seconds,id,x,y CSV, using MultiObjectCsvMerger.
 *
 * It takes the output file first, then one input file per object:
 * outputCsv inputCsv1 inputCsv2 ...
 * (the output can't be one of the inputs, because we read the inputs while writing the output)
 *
 * Usage (the JAR's main class is VideoSummaryApp, so we name this class with -cp):
 *   java -cp videoprocessor.jar io.github.nadia5129.centroidfinder.MultiObjectApp <outputCsv> <inputCsv1> <inputCsv2>
 */
public class MultiObjectApp {

    public static void main(String[] args) {
        //an output and at least two inputs
        if (args.length < 3) {
            System.err.println("Usage: MultiObjectApp <outputCsv> <inputCsv1> <inputCsv2> ...");
            //1 tells whoever ran the program that it failed
            System.exit(1);
            return;
        }

        //everything after the output is an input
        List<String> inputPaths = Arrays.asList(args).subList(1, args.length);
        try {
            merge(args[0], inputPaths);
        } catch (IOException e) {
            System.err.println("Error merging CSVs: " + e.getMessage());
            System.exit(1);
        }
    }

    //Reads the CSVs at inputPaths (object 1, object 2, ...) and writes the merged CSV to outputPath
    static void merge(String outputPath, List<String> inputPaths) throws IOException {
        //check this before opening anything: opening the output empties it
        if (inputPaths.contains(outputPath)) {
            throw new IOException("outputCsv must be a different file from every inputCsv");
        }

        List<Reader> inputs = new ArrayList<>();
        try {
            //open the inputs first, so a missing input doesn't leave an empty output file behind
            for (String path : inputPaths) {
                inputs.add(new FileReader(path));
            }
            //The try statement automatically closes the output, even if something fails
            try (Writer output = new FileWriter(outputPath)) {
                new MultiObjectCsvMerger().merge(inputs, output);
            }
        } finally {
            //finally always runs, so every input that was opened gets closed
            for (Reader input : inputs) {
                input.close();
            }
        }
    }
}
