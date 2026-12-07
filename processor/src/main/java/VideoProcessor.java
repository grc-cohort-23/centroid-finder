import java.util.List;

public class VideoProcessor {
  private final ImageGroupFinder finder;
  private final LargestGroupSelector selector;

  public VideoProcessor(
      ImageGroupFinder finder,
      LargestGroupSelector selector) {
    this.finder = finder;
    this.selector = selector;
  }

  /** Called as frames are processed with the frames done so far and the total. */
  public interface ProgressListener {
    void onProgress(int framesDone, int totalFrames);
  }

  public void process(FrameSource source, CsvWriter writer)
      throws Exception {
    process(source, writer, null);
  }

  /**
   * Processes every frame. If {@code listener} is not null it is told after
   * each frame how many are done. The total is -1 when the video length is
   * unknown.
   */
  public void process(
      FrameSource source, CsvWriter writer, ProgressListener listener)
      throws Exception {
    int totalFrames = source.totalFrames();
    int framesDone = 0;
    VideoFrame frame = source.nextFrame();

    while (frame != null) {
      List<Group> groups = finder.findConnectedGroups(frame.image());

      Coordinate centroid = selector.select(groups);

      writer.writeRow(frame.seconds(), centroid);

      framesDone++;
      if (listener != null) {
        listener.onProgress(framesDone, totalFrames);
      }

      frame = source.nextFrame();
    }
  }
}