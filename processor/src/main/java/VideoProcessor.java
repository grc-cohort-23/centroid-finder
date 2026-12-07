import java.awt.image.BufferedImage;
import java.util.List;

public class VideoProcessor {

    private final VideoFrameExtractor extractor;
    private final ImageGroupFinder groupFinder;
    private final CsvWriter writer;

    public VideoProcessor(VideoFrameExtractor extractor,
                          ImageGroupFinder groupFinder,
                          CsvWriter writer) {
        this.extractor = extractor;
        this.groupFinder = groupFinder;
        this.writer = writer;
    }

    public Coordinate findLargestCentroid(BufferedImage image) {
        List<Group> groups = groupFinder.findConnectedGroups(image);

        if (groups.isEmpty()) {
            return new Coordinate(-1, -1);
        }

        Group largest = groups.get(0);

        for (Group group : groups) {
            if (group.size() > largest.size()) {
                largest = group;
            }
        }

        return largest.centroid();
    }

    public void process() throws Exception {

        BasketballDistance tracker = new BasketballDistance();

        VideoFrame frame = extractor.nextFrame();

        while (frame != null) {

            Coordinate centroid = findLargestCentroid(frame.image());

            double distance;

            if (centroid.x() == -1 || centroid.y() == -1) {
                distance = tracker.addCoordinate(null);
            } else {
                distance = tracker.addCoordinate(centroid);
            }

            writer.writeRow(
                    frame.seconds(),
                    centroid,
                    distance,
                    tracker.getTotalDistance()
            );

            frame = extractor.nextFrame();
        }

        System.out.println("Total distance: "
                + tracker.getTotalDistance() + " pixels");
    }
}