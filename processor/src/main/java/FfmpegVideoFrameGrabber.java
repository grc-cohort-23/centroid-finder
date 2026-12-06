import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.FrameGrabber;
import org.bytedeco.javacv.Java2DFrameConverter;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.NoSuchElementException;

/**
 * An implementation of the VideoFrameGrabber interface that decodes a video file using
 * the JavaCV FFmpeg bindings.
 *
 * This class opens a video with FFmpegFrameGrabber and converts each decoded frame into a
 * BufferedImage using a Java2DFrameConverter. Each frame's timestamp (reported by FFmpeg in
 * microseconds) is converted to seconds since the start of the video.
 *
 * Frames come out the way a player would show them: if the file carries a display rotation
 * (phone clips recorded in portrait do), each frame is turned upright, see {@link FrameRotation}.
 *
 * One frame is read ahead of time so that hasNext() can report whether a frame is available
 * without consuming it.
 *
 * Error handling: JavaCV reports every decoding problem as a
 * {@link FrameGrabber.Exception}, which is a subclass of {@link IOException}. Failures while
 * opening the video surface from the constructor as an IOException. Failures while reading
 * later frames surface from {@link #nextFrame()} as an {@link UncheckedIOException}, because
 * the VideoFrameGrabber interface does not allow checked exceptions there. Callers can catch
 * those two types to tell "could not open" apart from "broke while reading".
 */
public class FfmpegVideoFrameGrabber implements VideoFrameGrabber, AutoCloseable {
    private final FFmpegFrameGrabber grabber;
    private final Java2DFrameConverter converter;
    private Frame lookaheadFrame;
    // Counter-clockwise quarter turns that show this video upright (0 for most videos); see FrameRotation.
    private final int quarterTurns;

    /**
     * Constructs a FfmpegVideoFrameGrabber that reads frames from the video at the given path.
     *
     * @param videoPath the path to the video file to decode
     * @throws IOException if the video file cannot be opened or started, or its first frame
     *         cannot be decoded (for example, the file is missing or is not a video)
     */
    public FfmpegVideoFrameGrabber(String videoPath) throws IOException {
        this.grabber = new FFmpegFrameGrabber(videoPath);
        this.converter = new Java2DFrameConverter();
        int turns;
        try {
            this.grabber.start();
            // Phone clips are stored sideways with a rotation flag that JavaCV reports but does not apply.
            turns = FrameRotation.quarterTurns(grabber.getDisplayRotation());
            this.lookaheadFrame = grabber.grabImage();
        } catch (FrameGrabber.Exception e) {
            // The constructor failed, so the caller never gets an object to close().
            // Release the native FFmpeg resources here so they don't leak.
            try {
                grabber.release();
            } catch (FrameGrabber.Exception releaseFailure) {
                e.addSuppressed(releaseFailure);
            }
            throw new IOException("Failed to open video: " + videoPath, e);
        }
        this.quarterTurns = turns;
    }

    /**
     * Returns whether another video frame is available to read.
     *
     * @return true if nextFrame() can be called again, false if the video is exhausted
     */
    @Override
    public boolean hasNext() {
        return lookaheadFrame != null;
    }

    /**
     * Returns the next decoded frame of the video along with its timestamp in seconds.
     *
     * @return a FrameData containing the next frame's image and its timestamp
     * @throws NoSuchElementException if there is no next frame available
     * @throws UncheckedIOException if the underlying grabber fails to read the following frame
     *         (the cause is the original {@link FrameGrabber.Exception})
     */
    @Override
    public FrameData nextFrame() {
        if (!hasNext()) {
            throw new NoSuchElementException("No more frames in video");
        }

        BufferedImage image = FrameRotation.rotate(converter.convert(lookaheadFrame), quarterTurns);
        // FFmpeg reports timestamps in microseconds, so convert to seconds.
        double timestamp = lookaheadFrame.timestamp / 1_000_000.0;

        advance();

        return new FrameData(image, timestamp);
    }

    /**
     * Returns the timestamp in seconds of the next frame without converting it to an image.
     *
     * @return the timestamp of the next frame, in seconds
     * @throws NoSuchElementException if there is no next frame available
     */
    @Override
    public double peekTimestamp() {
        if (!hasNext()) {
            throw new NoSuchElementException("No more frames in video");
        }
        return lookaheadFrame.timestamp / 1_000_000.0;
    }

    /**
     * Moves past the next frame without converting it to a BufferedImage, which skips the
     * pixel copy that nextFrame() does.
     *
     * @throws NoSuchElementException if there is no next frame available
     * @throws UncheckedIOException if the underlying grabber fails to read the following frame
     */
    @Override
    public void skipFrame() {
        if (!hasNext()) {
            throw new NoSuchElementException("No more frames in video");
        }
        advance();
    }

    private void advance() {
        try {
            lookaheadFrame = grabber.grabImage();
        } catch (FrameGrabber.Exception e) {
            // FrameGrabber.Exception is a checked IOException, but the VideoFrameGrabber
            // interface has no throws clause, so wrap it in the standard unchecked wrapper
            // for I/O failures.
            throw new UncheckedIOException("Failed to read next frame", e);
        }
    }

    /**
     * Stops the underlying FFmpeg grabber and releases its native resources.
     *
     * @throws FrameGrabber.Exception if the grabber fails to stop cleanly
     */
    @Override
    public void close() throws FrameGrabber.Exception {
        grabber.stop();
    }
}
