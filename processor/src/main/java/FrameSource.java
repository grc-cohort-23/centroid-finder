public interface FrameSource extends AutoCloseable {

  VideoFrame nextFrame() throws Exception;

  /**
   * The total number of frames in the video, or -1 if it is not known.
   * Used only to report progress, so an estimate is fine.
   */
  default int totalFrames() {
    return -1;
  }

  @Override
  void close() throws Exception;
}