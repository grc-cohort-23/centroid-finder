import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.FrameRecorder;
import org.bytedeco.javacv.Java2DFrameConverter;

/**
 * Writes the annotated video: the sampled frames with a box and an id label drawn on every track,
 * as an H.264 MP4 that plays in a browser.
 *
 * It is a {@link FrameListener}, so {@link TrackingApp} hands it each sampled frame as the video is
 * processed. The video has one frame per sampled frame, played at the sampling rate, so it lasts as
 * long as the original but looks like 10 frames per second at the default (a preview, not a copy).
 *
 * The file is only created when the first frame arrives, because the size of the frames is not known
 * before then. A video with no sampled frames therefore produces no file. H.264 in the yuv420p
 * pixel format needs an even width and height, so an odd edge loses its last pixel row or column.
 */
public class AnnotatedVideoWriter implements FrameListener, AutoCloseable {

    // Bright, well separated colors; a track id picks one, so an object keeps its color in the video
    // and in the results player.
    private static final Color[] PALETTE = {
        new Color(0xE6194B), new Color(0x3CB44B), new Color(0x4363D8), new Color(0xF58231),
        new Color(0x911EB4), new Color(0x00BCD4), new Color(0xFFE119), new Color(0xF032E6),
    };

    /** The counting line and its totals are drawn in this yellow. */
    private static final Color LINE_COLOR = new Color(0xFFE119);

    private final String outputPath;
    private final double fps;
    private final Java2DFrameConverter converter = new Java2DFrameConverter();
    private FFmpegFrameRecorder recorder;
    private LineCounter lineCounter;
    private BufferedImage canvas;
    private int framesWritten;

    /**
     * @param outputPath where to write the MP4 (the folder must exist)
     * @param fps the sampling rate of the frames that will arrive, which is the video's frame rate
     */
    public AnnotatedVideoWriter(String outputPath, double fps) {
        this.outputPath = outputPath;
        this.fps = fps;
    }

    /**
     * Draws a counting line, and how many tracks have crossed it so far, on every frame. The counter must
     * be given each frame before this writer is (so the numbers include the current frame).
     *
     * @param counter the counter whose line and counts to draw, or null for none
     */
    public void showLine(LineCounter counter) {
        this.lineCounter = counter;
    }

    /**
     * Draws the tracks on the frame and adds it to the video.
     *
     * @param image the decoded frame; it is copied, not changed
     * @param frame the tracks found in this frame
     * @throws OutputWriteException if the video cannot be started or written
     */
    @Override
    public void onFrame(BufferedImage image, FrameTracks frame) {
        try {
            if (recorder == null) {
                start(image.getWidth() & ~1, image.getHeight() & ~1);
            }
            Graphics2D g = canvas.createGraphics();
            try {
                g.drawImage(image, 0, 0, null);
                draw(g, frame, canvas.getHeight(), lineCounter);
            } finally {
                g.dispose();
            }
            recorder.record(converter.convert(canvas));
            framesWritten++;
        } catch (FrameRecorder.Exception e) {
            throw new OutputWriteException("Could not write the annotated video " + outputPath, e);
        }
    }

    private void start(int width, int height) throws FrameRecorder.Exception {
        if (width < 2 || height < 2) {
            throw new OutputWriteException("Frame too small for a video: " + width + "x" + height, null);
        }
        canvas = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        recorder = new FFmpegFrameRecorder(outputPath, width, height);
        recorder.setFormat("mp4");
        recorder.setVideoCodec(avcodec.AV_CODEC_ID_H264);
        recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
        recorder.setFrameRate(fps);
        // Near-lossless: the boxes are thin lines and 8 bit video blurs their edges at the default quality.
        recorder.setVideoOption("crf", "18");
        recorder.setVideoOption("preset", "veryfast");
        recorder.start();
    }

    private static void draw(Graphics2D g, FrameTracks frame, int frameHeight, LineCounter counter) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int fontSize = Math.max(12, frameHeight / 36);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, fontSize));
        g.setStroke(new BasicStroke(Math.max(2f, fontSize / 6f)));
        FontMetrics metrics = g.getFontMetrics();

        for (Track track : frame.tracks()) {
            Box box = track.detection().box();
            Color color = colorFor(track.id());
            g.setColor(color);
            g.drawRect(box.x(), box.y(), box.width(), box.height());

            String label = track.detection().label() + " #" + track.id();
            int labelWidth = metrics.stringWidth(label) + 6;
            int labelHeight = metrics.getHeight();
            // Above the box when there is room, otherwise just inside its top edge.
            int labelY = box.y() - labelHeight >= 0 ? box.y() - labelHeight : box.y();
            g.fillRect(box.x(), labelY, labelWidth, labelHeight);
            g.setColor(isLight(color) ? Color.BLACK : Color.WHITE);
            g.drawString(label, box.x() + 3, labelY + metrics.getAscent());
        }

        if (counter != null) {
            drawLine(g, counter, metrics, fontSize);
        }
    }

    /** The counting line in yellow, and the running totals in the top-left corner. */
    private static void drawLine(Graphics2D g, LineCounter counter, FontMetrics metrics, int fontSize) {
        Line line = counter.line();
        g.setColor(LINE_COLOR);
        g.setStroke(new BasicStroke(Math.max(2f, fontSize / 6f)));
        g.drawLine(line.x1(), line.y1(), line.x2(), line.y2());

        String totals = "left to right: " + counter.leftToRight() + "   right to left: " + counter.rightToLeft();
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, 0, metrics.stringWidth(totals) + 10, metrics.getHeight() + 4);
        g.setColor(LINE_COLOR);
        g.drawString(totals, 5, metrics.getAscent() + 2);
    }

    /**
     * The color a track id is drawn in. The same id always gets the same color.
     *
     * @param trackId a track id (1 or more)
     * @return one of the palette colors
     */
    static Color colorFor(int trackId) {
        return PALETTE[Math.floorMod(trackId - 1, PALETTE.length)];
    }

    private static boolean isLight(Color color) {
        return (0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue()) > 160;
    }

    /**
     * Says whether at least one frame was written, so a video file exists.
     *
     * @return true once the first frame has been recorded
     */
    public boolean hasOutput() {
        return framesWritten > 0;
    }

    /**
     * The file name (without folders) of the video, as the summary JSON should report it.
     *
     * @return the name of the output file
     */
    public String fileName() {
        return Path.of(outputPath).getFileName().toString();
    }

    /**
     * Finishes the file. Safe to call when no frame was written.
     *
     * @throws OutputWriteException if the video cannot be finished
     */
    @Override
    public void close() {
        if (recorder == null) {
            return;
        }
        try {
            recorder.stop();
            recorder.release();
        } catch (FrameRecorder.Exception e) {
            throw new OutputWriteException("Could not finish the annotated video " + outputPath, e);
        } finally {
            recorder = null;
        }
    }
}
