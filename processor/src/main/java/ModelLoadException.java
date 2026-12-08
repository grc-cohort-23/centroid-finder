/**
 * Thrown by a Detector whose model file is missing or cannot be loaded. {@link TrackingApp}
 * turns it into exit code 7. No mode that exists today needs a model (the color detector does
 * not), so only the later model-based modes throw it.
 */
public class ModelLoadException extends RuntimeException {

    /**
     * @param message what went wrong, for example which model file was missing
     * @param cause the underlying error, or null
     */
    public ModelLoadException(String message, Throwable cause) {
        super(message, cause);
    }
}
