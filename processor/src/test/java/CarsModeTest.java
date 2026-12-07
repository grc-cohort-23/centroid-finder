import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The cars mode: the objects mode with the vehicle classes and an optional counting line. Flags, the
 * class filter, the summary format and a full run need no model: the full run swaps in the color detector,
 * which follows the red square of {@code ball.mp4} (2 seconds at 10 fps, 160 x 120, its center moving right
 * 4 pixels a frame from x = 29 to x = 105 at y = 59), so exactly one crossing of a vertical line at x = 60 is
 * expected.
 */
public class CarsModeTest {

    private static final String[] BASE = {
        "--input", "in.mp4", "--output", "o.tracks.csv", "--summary", "o.summary.json", "--mode", "cars"};

    private static String[] withFlags(String... extra) {
        List<String> args = new ArrayList<>(List.of(BASE));
        args.addAll(List.of(extra));
        return args.toArray(new String[0]);
    }

    private static ArgumentParser.ArgumentException refusal(String... args) {
        return assertThrows(ArgumentParser.ArgumentException.class, () -> ArgumentParser.parseTrackingArguments(args));
    }

    // ---- the preset ----

    @Test
    void theVehiclePresetIsBicycleCarMotorcycleBusAndTruck() {
        List<String> names = CocoClasses.VEHICLES.stream().map(CocoClasses::nameOf).toList();

        assertEquals(List.of("bicycle", "car", "motorcycle", "bus", "truck"), names);
        assertThrows(UnsupportedOperationException.class, () -> CocoClasses.VEHICLES.add(1));
    }

    @Test
    void theVehicleFilterReportsVehiclesAndNeverPeopleOrAnimals() {
        float[][] boxes = {{0.2f, 0.5f, 0.2f, 0.2f}, {0.5f, 0.5f, 0.2f, 0.2f}, {0.8f, 0.5f, 0.2f, 0.2f}, {0.5f, 0.2f, 0.2f, 0.2f}};
        float[][] logits = new float[4][CocoClasses.COLUMNS];
        for (float[] row : logits) {
            java.util.Arrays.fill(row, -10f);
        }
        logits[0][CocoClasses.idOf("person")] = 6f;
        logits[1][CocoClasses.idOf("truck")] = 5f;
        logits[2][CocoClasses.idOf("cat")] = 6f;
        logits[3][CocoClasses.idOf("bus")] = 4f;

        List<Detection> found = OnnxObjectDetector.decode(boxes, logits, 100, 100, CocoClasses.VEHICLES, 0.4f);

        assertEquals(List.of("truck", "bus"), found.stream().map(Detection::label).toList());
    }

    // ---- flags ----

    @Test
    void carsMode_usesTheVehiclesAndNeedsNoLine() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(withFlags());

        assertEquals("cars", arguments.mode());
        assertEquals(CocoClasses.VEHICLES, arguments.classIds());
        assertEquals(ArgumentParser.DEFAULT_OBJECT_CONFIDENCE, arguments.confidence());
        assertNull(arguments.line());
    }

    @Test
    void carsMode_readsALineAndAConfidence() throws Exception {
        ArgumentParser.TrackingArguments arguments = ArgumentParser.parseTrackingArguments(
                withFlags("--line", "60,119,60,0", "--confidence", "0.55"));

        assertEquals(new Line(60, 119, 60, 0), arguments.line());
        assertEquals(0.55, arguments.confidence());
    }

    @Test
    void carsMode_refusesABadLine() {
        for (String bad : new String[] {"", "1,2,3", "a,b,c,d", "5,5,5,5", "1.5,2,3,4"}) {
            ArgumentParser.ArgumentException e = refusal(withFlags("--line", bad));
            assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem(), bad);
            assertTrue(e.getMessage().contains("--line must be"), e.getMessage());
        }
    }

    @Test
    void carsMode_refusesClassesAndPointsToTheObjectsMode() {
        ArgumentParser.ArgumentException e = refusal(withFlags("--classes", "car"));

        assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem());
        assertTrue(e.getMessage().contains("--mode objects --classes"), e.getMessage());
    }

    @Test
    void onlyTheCarsModeTakesALine() {
        for (String mode : new String[] {"objects", "animals", "motion", "faces", "color"}) {
            List<String> args = new ArrayList<>(List.of("--input", "i", "--output", "o", "--summary", "s", "--mode", mode));
            if (mode.equals("color")) {
                args.addAll(List.of("--color", "FF0000", "--threshold", "10"));
            }
            args.addAll(List.of("--line", "1,2,3,4"));

            ArgumentParser.ArgumentException e = refusal(args.toArray(new String[0]));

            assertEquals(ArgumentParser.Problem.BAD_USAGE, e.getProblem(), mode);
            assertTrue(e.getMessage().contains("does not use --line"), mode + ": " + e.getMessage());
        }
    }

    // ---- the summary format ----

    private static final TrackingResult EMPTY = new TrackingResult(List.of(), 160, 120, 2.0);

    @Test
    void theSummaryHasACrossingsObjectOnlyWhenThereWasALine() {
        LineCounter counter = new LineCounter(new Line(60, 119, 60, 0));
        counter.onFrame(null, new FrameTracks(0, 0.0, List.of(new Track(1, new Detection("car", 1.0, new Coordinate(40, 50), 9)))));
        counter.onFrame(null, new FrameTracks(1, 0.1, List.of(new Track(1, new Detection("car", 1.0, new Coordinate(80, 50), 9)))));

        String withLine = SummaryJsonWriter.toJson("cars", "{}", 10.0, EMPTY, null, counter.result());
        String withoutLine = SummaryJsonWriter.toJson("cars", "{}", 10.0, EMPTY, null, null);

        assertTrue(withLine.contains("  \"crossings\": { \"line\": \"60,119,60,0\", \"left_to_right\": 1, \"right_to_left\": 0, "
                + "\"by_label\": { \"car\": { \"left_to_right\": 1, \"right_to_left\": 0 } } },\n"), withLine);
        assertFalse(withoutLine.contains("crossings"), withoutLine);
        assertEquals(withoutLine, SummaryJsonWriter.toJson("cars", "{}", 10.0, EMPTY, null), "the old call is unchanged");
    }

    @Test
    void aLineWithNoCrossingsGivesEmptyTotals() {
        String json = SummaryJsonWriter.toJson("cars", "{}", 10.0, EMPTY, null, new LineCounter(new Line(1, 2, 3, 4)).result());

        assertTrue(json.contains("\"crossings\": { \"line\": \"1,2,3,4\", \"left_to_right\": 0, \"right_to_left\": 0, \"by_label\": {} },"), json);
    }

    // ---- a full run, with the color detector standing in for the model ----

    private static TrackingApp.Setup colorDetectorSetup(ArgumentParser.TrackingArguments arguments) {
        ImageGroupFinder finder = new BinarizingImageGroupFinder(
                new DistanceImageBinarizer(new EuclideanColorDistance(), 0xFF0000, 100), new DfsBinaryGroupFinder());
        return new TrackingApp.Setup(new ColorDetector(finder), "{}");
    }

    @Test
    void run_countsTheRedSquareCrossingTheLineOnceAndDrawsTheLine(@TempDir Path dir) throws Exception {
        Path video = dir.resolve("o.annotated.mp4");
        String[] args = {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("o.tracks.csv").toString(),
            "--summary", dir.resolve("o.summary.json").toString(),
            "--mode", "cars", "--line", "60,119,60,0", "--annotated", video.toString()};

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(args, TrackingAppCarsHelper::setup));

        String summary = Files.readString(dir.resolve("o.summary.json"));
        assertTrue(summary.contains("\"crossings\": { \"line\": \"60,119,60,0\", \"left_to_right\": 1, \"right_to_left\": 0, "
                + "\"by_label\": { \"target\": { \"left_to_right\": 1, \"right_to_left\": 0 } } }"), summary);

        // The line is yellow on the annotated video, in a part of the frame the square never covers (y = 100).
        List<BufferedImage> frames = new ArrayList<>();
        try (FfmpegVideoFrameGrabber grabber = new FfmpegVideoFrameGrabber(video.toString())) {
            while (grabber.hasNext()) {
                BufferedImage copy = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
                copy.getGraphics().drawImage(grabber.nextFrame().frame(), 0, 0, null);
                frames.add(copy);
            }
        }
        assertEquals(20, frames.size());
        boolean yellowOnTheLine = false;
        for (int x = 58; x <= 62 && !yellowOnTheLine; x++) {
            int rgb = frames.get(10).getRGB(x, 100);
            yellowOnTheLine = ((rgb >> 16) & 0xFF) > 200 && ((rgb >> 8) & 0xFF) > 170 && (rgb & 0xFF) < 120;
        }
        assertTrue(yellowOnTheLine, "the counting line should be drawn in yellow");
    }

    @Test
    void run_withoutALineWritesNoCrossings(@TempDir Path dir) throws Exception {
        String[] args = {
            "--input", FfmpegVideoFrameGrabberTest.fixtureVideoPath(),
            "--output", dir.resolve("o.tracks.csv").toString(),
            "--summary", dir.resolve("o.summary.json").toString(),
            "--mode", "cars"};

        assertEquals(VideoSummaryApp.EXIT_OK, TrackingApp.run(args, TrackingAppCarsHelper::setup));

        assertFalse(Files.readString(dir.resolve("o.summary.json")).contains("crossings"));
    }

    /** The setup that swaps the model for the color detector, as a method so it can be a method reference. */
    private static final class TrackingAppCarsHelper {
        static TrackingApp.Setup setup(ArgumentParser.TrackingArguments arguments) {
            return colorDetectorSetup(arguments);
        }
    }
}
