import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A simple multi-object Tracker: it gives each detection the id of the known track whose last box
 * overlaps it the most (intersection over union), and starts a new track for a detection that
 * overlaps none of them well enough.
 *
 * Matching is greedy: all detection and track pairs are ranked by how well they match, and the best
 * pairs are taken first. Overlap is the main signal. A fast or thin object (a moving edge only a few
 * pixels wide) can move farther in one frame than it is wide, so its boxes do not overlap at all; for
 * that case a pair also matches when the box centers are close compared with the box size. That is good enough for a few slow objects (motion, faces) and needs no library. A
 * track that is not matched stays alive for a few frames, so an object that is missed once keeps
 * its id when it comes back; after that its id is retired and never reused.
 *
 * A track only appears in the result for a frame where it was matched to a detection, so a frame
 * where the object was missed has no row for it.
 */
public class IouTracker implements Tracker {
    /** Default minimum overlap for two boxes to count as the same object. */
    public static final double DEFAULT_MIN_IOU = 0.3;

    /**
     * Two boxes that do not overlap still match when their centers are within this many times the
     * longer side of the larger box.
     */
    public static final double MAX_CENTER_JUMP = 1.5;

    /** Default number of consecutive missed frames after which a track is forgotten. */
    public static final int DEFAULT_MAX_MISSED_FRAMES = 5;

    /** What the tracker remembers about one object. */
    private static final class Known {
        Box lastBox;
        int missedFrames = 0;

        Known(Box lastBox) {
            this.lastBox = lastBox;
        }
    }

    /** One possible match between a detection and a known track. */
    private record Pair(int detectionIndex, int trackId, double score) {}

    private final double minIou;
    private final int maxMissedFrames;
    private final Map<Integer, Known> known = new LinkedHashMap<>();
    private int nextId = 1;

    /** Constructs a tracker with the default overlap and patience. */
    public IouTracker() {
        this(DEFAULT_MIN_IOU, DEFAULT_MAX_MISSED_FRAMES);
    }

    /**
     * Constructs a tracker.
     *
     * @param minIou the smallest overlap (0.0 to 1.0) at which a detection continues a track
     * @param maxMissedFrames how many frames in a row a track may go unmatched before it is forgotten
     */
    public IouTracker(double minIou, int maxMissedFrames) {
        this.minIou = minIou;
        this.maxMissedFrames = maxMissedFrames;
    }

    /**
     * Matches this frame's detections to the known tracks, starts tracks for the rest, and ages
     * the tracks that found no match.
     *
     * @param timestamp seconds since the start of the video (unused: matching is by overlap only)
     * @param detections what the detector found in this frame
     * @return one track per detection, in the order of the detections
     */
    @Override
    public List<Track> update(double timestamp, List<Detection> detections) {
        List<Pair> pairs = new ArrayList<>();
        for (int d = 0; d < detections.size(); d++) {
            for (Map.Entry<Integer, Known> entry : known.entrySet()) {
                double score = matchScore(detections.get(d).box(), entry.getValue().lastBox);
                if (score > 0) {
                    pairs.add(new Pair(d, entry.getKey(), score));
                }
            }
        }
        // Best match first; ties go to the older track so ids stay stable.
        pairs.sort(Comparator.comparingDouble(Pair::score).reversed().thenComparingInt(Pair::trackId));

        Integer[] assigned = new Integer[detections.size()];
        java.util.Set<Integer> matchedTracks = new java.util.HashSet<>();
        for (Pair pair : pairs) {
            if (assigned[pair.detectionIndex()] == null && !matchedTracks.contains(pair.trackId())) {
                assigned[pair.detectionIndex()] = pair.trackId();
                matchedTracks.add(pair.trackId());
            }
        }

        List<Track> tracks = new ArrayList<>();
        for (int d = 0; d < detections.size(); d++) {
            Detection detection = detections.get(d);
            Integer id = assigned[d];
            if (id == null) {
                id = nextId++;
                known.put(id, new Known(detection.box()));
            } else {
                Known track = known.get(id);
                track.lastBox = detection.box();
                track.missedFrames = 0;
            }
            tracks.add(new Track(id, detection));
        }

        Iterator<Map.Entry<Integer, Known>> iterator = known.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Known> entry = iterator.next();
            boolean seenThisFrame = matchedTracks.contains(entry.getKey())
                    || tracks.stream().anyMatch(track -> track.id() == entry.getKey());
            if (!seenThisFrame && ++entry.getValue().missedFrames > maxMissedFrames) {
                iterator.remove();
            }
        }
        return tracks;
    }

    /**
     * Scores how well a detection's box matches a track's last box. Matches by overlap score from 1
     * to 2 (so they always beat distance-only matches); matches by center distance only score from
     * 0 to 1, higher for closer centers. No match scores 0.
     *
     * @param box the box of the new detection
     * @param last the last box of the known track
     * @return 0 for no match, otherwise a positive score where bigger is better
     */
    private double matchScore(Box box, Box last) {
        double iou = box.iou(last);
        if (iou >= minIou) {
            return 1.0 + iou;
        }
        double dx = (box.x() + box.width() / 2.0) - (last.x() + last.width() / 2.0);
        double dy = (box.y() + box.height() / 2.0) - (last.y() + last.height() / 2.0);
        double distance = Math.hypot(dx, dy);
        double longestSide = Math.max(Math.max(box.width(), box.height()), Math.max(last.width(), last.height()));
        double limit = MAX_CENTER_JUMP * longestSide;
        return distance <= limit ? 1.0 - distance / (limit + 1.0) : 0.0;
    }
}
