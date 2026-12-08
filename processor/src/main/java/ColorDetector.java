import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The original color pipeline as a Detector: every connected group of pixels near the target
 * color becomes one detection, largest group first.
 *
 * It wraps an ImageGroupFinder (binarize by color distance, then group), so the pixels it
 * finds are exactly the ones the pipeline found before Detector existed.
 */
public class ColorDetector implements Detector {
    /** The label every color detection gets, since the pipeline only knows "near the color". */
    public static final String LABEL = "target";

    private final ImageGroupFinder imageGroupFinder;

    /**
     * Constructs a ColorDetector on top of an existing image group finder.
     *
     * @param imageGroupFinder finds the groups of matching pixels in a frame, largest first
     */
    public ColorDetector(ImageGroupFinder imageGroupFinder) {
        this.imageGroupFinder = imageGroupFinder;
    }

    /**
     * Finds the groups of matching pixels in one frame.
     *
     * @param frame the decoded video frame
     * @return one detection per group, in the order the group finder returned them (largest
     *         first); empty when no pixel matched
     */
    @Override
    public List<Detection> detect(BufferedImage frame) {
        List<Detection> detections = new ArrayList<>();
        for (Group group : imageGroupFinder.findConnectedGroups(frame)) {
            // A group from the real finder always has a box; stub finders in tests may not.
            Box box = group.box() != null ? group.box() : Box.around(group.centroid());
            detections.add(new Detection(LABEL, 1.0, group.centroid(), group.size(), box));
        }
        return detections;
    }
}
