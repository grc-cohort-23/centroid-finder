package io.github.nadia5129.centroidfinder;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;

/**
 * Turns a seconds,x,y CSV (made by VideoSummaryApp) into a
 * seconds,x,y,speed,direction CSV, using SpeedDirectionCalculator.
 *
 * It takes two command line arguments: inputCsv outputCsv
 * (they must be different files, because we read one while writing the other)
 *
 * Usage (the JAR's main class is VideoSummaryApp, so we name this class with -cp):
 *   java -cp videoprocessor.jar io.github.nadia5129.centroidfinder.SpeedDirectionApp <inputCsv> <outputCsv>
 */
public class SpeedDirectionApp {

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Usage: SpeedDirectionApp <inputCsv> <outputCsv>");
            //1 tells whoever ran the program that it failed
            System.exit(1);
            return;
        }

        try {
            convert(args[0], args[1]);
        } catch (IOException e) {
            System.err.println("Error adding speed and direction: " + e.getMessage());
            System.exit(1);
        }
    }

    //Reads the CSV at inputPath and writes the CSV with speed and direction to outputPath
    static void convert(String inputPath, String outputPath) throws IOException {
        if (inputPath.equals(outputPath)) {
            throw new IOException("inputCsv and outputCsv must be different files");
        }
        //The try statement automatically closes both files, even if something fails
        try (Reader input = new FileReader(inputPath);
             Writer output = new FileWriter(outputPath)) {
            new SpeedDirectionCalculator().addSpeedAndDirection(input, output);
        }
    }
}
