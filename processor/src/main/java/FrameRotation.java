import java.awt.image.BufferedImage;

/**
 * Turns decoded frames the right way up for videos that carry a rotation flag.
 *
 * Phones record every clip in the sensor's landscape orientation and add a "display rotation" to
 * the file, which players and ffmpeg's thumbnail command apply. JavaCV reports that rotation but
 * hands over the unrotated frame, so without this class a portrait clip is processed sideways:
 * the tracked coordinates would not match the thumbnail the user picks a color or box from, or the
 * video shown in the browser.
 *
 * Used by {@link FfmpegVideoFrameGrabber}, so every mode (color, motion, faces, click) sees
 * upright frames.
 */
public final class FrameRotation {

    private FrameRotation() {
    }

    /**
     * Converts a display rotation in degrees into whole counter-clockwise quarter turns.
     *
     * The angle follows FFmpeg's convention: positive is counter-clockwise, so an iPhone clip
     * recorded in portrait reports -90 (a clockwise quarter turn is needed to show it upright).
     * Angles that are not a multiple of 90 are rounded to the nearest quarter turn.
     *
     * @param degrees the display rotation reported by the grabber (may be NaN, negative or above 360)
     * @return 0, 1, 2 or 3 counter-clockwise quarter turns
     */
    public static int quarterTurns(double degrees) {
        if (Double.isNaN(degrees) || Double.isInfinite(degrees)) {
            return 0;
        }
        long quarters = Math.round(degrees / 90.0);
        return (int) (((quarters % 4) + 4) % 4);
    }

    /**
     * Rotates an image counter-clockwise by whole quarter turns. The source image is not changed.
     *
     * With one or three turns the width and height swap. With zero turns the same image is
     * returned (no copy), so the common case of an upright clip costs nothing.
     *
     * @param source the image to rotate
     * @param quarterTurns counter-clockwise quarter turns, as returned by {@link #quarterTurns(double)}
     * @return the rotated image, or {@code source} itself when no rotation is needed
     */
    public static BufferedImage rotate(BufferedImage source, int quarterTurns) {
        int turns = ((quarterTurns % 4) + 4) % 4;
        if (turns == 0) {
            return source;
        }

        int width = source.getWidth();
        int height = source.getHeight();
        boolean swapsAxes = turns != 2;
        int type = source.getType() == BufferedImage.TYPE_CUSTOM ? BufferedImage.TYPE_INT_RGB : source.getType();
        BufferedImage rotated = new BufferedImage(swapsAxes ? height : width, swapsAxes ? width : height, type);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = source.getRGB(x, y);
                switch (turns) {
                    case 1 -> rotated.setRGB(y, width - 1 - x, rgb);
                    case 2 -> rotated.setRGB(width - 1 - x, height - 1 - y, rgb);
                    default -> rotated.setRGB(height - 1 - y, x, rgb);
                }
            }
        }
        return rotated;
    }
}
