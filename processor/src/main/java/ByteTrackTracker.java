import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A multi-object tracker based on the ByteTrack algorithm (Zhang et al., 2022).
 *
 * <p>ByteTrack's key insight: even low-confidence detections carry useful signal for recovering
 * occluded tracks. Each frame the update works in two passes:
 * <ol>
 *   <li>Match high-confidence detections against all active tracks (IoU ≥ {@code highIouThresh}).
 *   <li>Match surviving low-confidence detections against the tracks that were left unmatched in
 *       pass 1 (IoU ≥ {@code lowIouThresh}). Pass 2 recovers tracks that the detector briefly
 *       lost confidence in.
 * </ol>
 *
 * <p>Each active track maintains a {@link KalmanBox} that predicts where the object will be next
 * frame; matching is done against those predictions. The Kalman filter is also designed to be
 * reused by the 3D tracker (D-B8).
 *
 * <p>A track that goes unmatched for more than {@code maxMissedFrames} consecutive frames is
 * removed; track ids are never reused.
 */
public class ByteTrackTracker implements Tracker {

    /** Default minimum detector confidence for first-pass (high) detections. */
    public static final double DEFAULT_HIGH_CONF  = 0.6;
    /** Default minimum overlap for high-confidence matching. */
    public static final double DEFAULT_HIGH_IOU   = 0.3;
    /** Default minimum overlap for low-confidence (second-pass) matching. */
    public static final double DEFAULT_LOW_IOU    = 0.2;
    /** Default consecutive missed frames before a track is forgotten. */
    public static final int    DEFAULT_MAX_MISSED = 30;

    private static final class TrackedObject {
        final KalmanBox kalman;
        Detection lastDetection;
        int missedFrames = 0;

        TrackedObject(Detection detection) {
            kalman = new KalmanBox(detection.box());
            lastDetection = detection;
        }
    }

    private record Candidate(int detectionIndex, int trackId, double iou) {}

    private final double highConf;
    private final double highIouThresh;
    private final double lowIouThresh;
    private final int maxMissedFrames;

    private final Map<Integer, TrackedObject> tracks = new LinkedHashMap<>();
    private int nextId = 1;

    /** Constructs a tracker with default thresholds. */
    public ByteTrackTracker() {
        this(DEFAULT_HIGH_CONF, DEFAULT_HIGH_IOU, DEFAULT_LOW_IOU, DEFAULT_MAX_MISSED);
    }

    /**
     * Constructs a tracker with explicit thresholds.
     *
     * @param highConf       minimum detector confidence for first-pass detections
     * @param highIouThresh  minimum IoU to accept a match in pass 1
     * @param lowIouThresh   minimum IoU to accept a match in pass 2
     * @param maxMissedFrames how many consecutive frames a track may go unmatched
     */
    public ByteTrackTracker(double highConf, double highIouThresh, double lowIouThresh, int maxMissedFrames) {
        this.highConf = highConf;
        this.highIouThresh = highIouThresh;
        this.lowIouThresh = lowIouThresh;
        this.maxMissedFrames = maxMissedFrames;
    }

    /**
     * Runs one frame of two-pass ByteTrack matching and returns a track for every matched
     * detection. Unmatched detections above the high-confidence threshold start new tracks.
     * Low-confidence detections that are not matched in pass 2 are silently dropped.
     *
     * @param timestamp seconds since the start of the video (unused; matching is by IoU)
     * @param detections all detections the detector found in this frame
     * @return one track per matched or newly started detection, in detection order
     */
    @Override
    public List<Track> update(double timestamp, List<Detection> detections) {
        // Step 1: predict every tracked box forward one frame
        for (TrackedObject t : tracks.values()) t.kalman.predict();

        // Step 2: partition detections by confidence
        List<Integer> highIdx = new ArrayList<>();
        List<Integer> lowIdx  = new ArrayList<>();
        for (int i = 0; i < detections.size(); i++) {
            if (detections.get(i).confidence() >= highConf) highIdx.add(i);
            else lowIdx.add(i);
        }

        // Step 3: first pass — high-confidence detections vs. all active tracks
        List<Integer> activeIds = new ArrayList<>(tracks.keySet());
        boolean[] detMatched  = new boolean[detections.size()];
        boolean[] trackMatched = new boolean[activeIds.size()];

        greedyMatch(detections, highIdx, activeIds, highIouThresh, detMatched, trackMatched);

        // Step 4: second pass — low-confidence detections vs. unmatched tracks only
        List<Integer> unmatchedTrackIds = new ArrayList<>();
        for (int t = 0; t < activeIds.size(); t++) {
            if (!trackMatched[t]) unmatchedTrackIds.add(activeIds.get(t));
        }
        // build a fresh index for the second pass
        boolean[] lowDetMatched  = new boolean[detections.size()];
        boolean[] lowTrackMatched = new boolean[unmatchedTrackIds.size()];
        greedyMatch(detections, lowIdx, unmatchedTrackIds, lowIouThresh, lowDetMatched, lowTrackMatched);

        // mark the second-pass matches as matched
        for (int i = 0; i < lowIdx.size(); i++) {
            if (lowDetMatched[lowIdx.get(i)]) detMatched[lowIdx.get(i)] = true;
        }
        for (int i = 0; i < unmatchedTrackIds.size(); i++) {
            if (lowTrackMatched[i]) {
                int idx = activeIds.indexOf(unmatchedTrackIds.get(i));
                if (idx >= 0) trackMatched[idx] = true;
            }
        }

        // Step 5: update Kalman filter and build output for all matched detections
        List<Track> result = new ArrayList<>();
        // We need to record which detection maps to which track id; build that map
        // by re-running the matching results (they were applied to detMatched above).
        // For simplicity, build a parallel array in detection-index order.
        Integer[] detToTrack = new Integer[detections.size()];
        // replay pass 1 to find the assignments
        replayMatch(detections, highIdx, activeIds, highIouThresh, detToTrack, new boolean[activeIds.size()]);
        // replay pass 2 for still-unassigned low detections
        boolean[] pass2TrackUsed = new boolean[unmatchedTrackIds.size()];
        replayMatch(detections, lowIdx, unmatchedTrackIds, lowIouThresh, detToTrack, pass2TrackUsed);

        // Update matched tracks
        for (int i = 0; i < detections.size(); i++) {
            if (detToTrack[i] != null) {
                TrackedObject t = tracks.get(detToTrack[i]);
                t.kalman.update(detections.get(i).box());
                t.lastDetection = detections.get(i);
                t.missedFrames = 0;
                result.add(new Track(detToTrack[i], detections.get(i)));
            }
        }

        // Step 6: start new tracks for unmatched high-confidence detections
        for (int i : highIdx) {
            if (detToTrack[i] == null) {
                int id = nextId++;
                tracks.put(id, new TrackedObject(detections.get(i)));
                result.add(new Track(id, detections.get(i)));
            }
        }

        // Step 7: age unmatched tracks and remove expired ones
        java.util.Set<Integer> usedIds = new java.util.HashSet<>();
        for (Track t : result) usedIds.add(t.id());

        Iterator<Map.Entry<Integer, TrackedObject>> it = tracks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, TrackedObject> entry = it.next();
            if (!usedIds.contains(entry.getKey())) {
                if (++entry.getValue().missedFrames > maxMissedFrames) it.remove();
            }
        }

        return result;
    }

    /**
     * Runs greedy IoU matching: sorts all (detection, track) pairs by descending IoU and takes
     * the best non-conflicting pairs above the threshold. Writes the winning detection index into
     * {@code detToTrack} when given; writes true into {@code detMatched} and {@code trackMatched}
     * for every accepted pair.
     */
    private void greedyMatch(
            List<Detection> detections,
            List<Integer> detIdxs,
            List<Integer> trackIds,
            double minIou,
            boolean[] detMatched,
            boolean[] trackMatched) {
        replayMatchInto(detections, detIdxs, trackIds, minIou, null, detMatched, trackMatched);
    }

    /**
     * Same as {@code greedyMatch} but also fills {@code detToTrack} when non-null.
     * Separated to keep the replay-only path allocation-free.
     */
    private void replayMatch(
            List<Detection> detections,
            List<Integer> detIdxs,
            List<Integer> trackIds,
            double minIou,
            Integer[] detToTrack,
            boolean[] trackMatched) {
        boolean[] detMatched = new boolean[detections.size()];
        replayMatchInto(detections, detIdxs, trackIds, minIou, detToTrack, detMatched, trackMatched);
    }

    private void replayMatchInto(
            List<Detection> detections,
            List<Integer> detIdxs,
            List<Integer> trackIds,
            double minIou,
            Integer[] detToTrack,
            boolean[] detMatched,
            boolean[] trackMatched) {
        List<Candidate> pairs = new ArrayList<>();
        for (int di : detIdxs) {
            Box dBox = detections.get(di).box();
            for (int ti = 0; ti < trackIds.size(); ti++) {
                Box tBox = tracks.get(trackIds.get(ti)).kalman.predictedBox();
                double iou = dBox.iou(tBox);
                if (iou >= minIou) pairs.add(new Candidate(di, ti, iou));
            }
        }
        pairs.sort(Comparator.comparingDouble(Candidate::iou).reversed()
                             .thenComparingInt(Candidate::trackId));
        for (Candidate c : pairs) {
            if (!detMatched[c.detectionIndex()] && !trackMatched[c.trackId()]) {
                detMatched[c.detectionIndex()] = true;
                trackMatched[c.trackId()] = true;
                if (detToTrack != null) detToTrack[c.detectionIndex()] = trackIds.get(c.trackId());
            }
        }
    }
}
