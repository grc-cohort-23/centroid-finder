/**
 * Prints "PROGRESS <percent>" lines to standard output so the server can show
 * a progress bar. A line is printed only when the whole percent changes, and
 * the percent stays at 99 or below: the job is only finished once the program
 * exits. Prints nothing when the total number of frames is unknown.
 */
public class ConsoleProgress implements VideoProcessor.ProgressListener {
  private int lastPercent = -1;

  @Override
  public void onProgress(int framesDone, int totalFrames) {
    int percent = percent(framesDone, totalFrames);

    if (percent >= 0 && percent != lastPercent) {
      lastPercent = percent;
      System.out.println("PROGRESS " + percent);
      System.out.flush();
    }
  }

  /** Whole percent from 0 to 99, or -1 if the total is unknown. */
  static int percent(int framesDone, int totalFrames) {
    if (totalFrames <= 0) {
      return -1;
    }

    long percent = (long) framesDone * 100 / totalFrames;
    return (int) Math.min(percent, 99);
  }
}
