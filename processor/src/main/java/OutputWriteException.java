/**
 * An output file could not be written while the video was being processed. It is unchecked so it
 * can come out of a {@link FrameListener}, which cannot throw checked exceptions;
 * {@link TrackingApp} turns it into the "output write failed" exit code.
 */
public class OutputWriteException extends RuntimeException {

    /**
     * @param message what could not be written
     * @param cause the underlying error
     */
    public OutputWriteException(String message, Throwable cause) {
        super(message, cause);
    }
}
