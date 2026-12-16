package name.ulbricht.synthesizer.view;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

/// Draws the samples that were written to the audio output, one curve per channel.
///
/// The picture shows the signal itself and not a signal recomputed from the settings, which is what
/// makes the amplitude ramps, the panning and a limited chord visible.
public final class ScopeView extends CanvasView {

    /// Gap between the two curves.
    private static final double GAP = 8;

    /// Distance of a label from the edge of the area.
    private static final double LABEL_MARGIN = 4;

    private static final Color LEFT_COLOR = Color.rgb(0x1F, 0x77, 0xB4);
    private static final Color RIGHT_COLOR = Color.rgb(0xD9, 0x69, 0x1A);

    private MainViewModel viewModel;

    private float[] left = new float[0];
    private float[] right = new float[0];
    private int displayFrames;

    /// Creates a new scope view.
    public ScopeView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
    }

    /// Sets the view model to read the samples from.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.viewModel = viewModel;

        this.displayFrames = viewModel.getDisplayFrames();

        final var sampleFrames = viewModel.getSampleFrames();
        this.left = new float[sampleFrames];
        this.right = new float[sampleFrames];
    }

    @Override
    protected void draw(final GraphicsContext graphics, final double width, final double height) {
        final var curveHeight = (height - GAP) / 2;

        if (this.viewModel == null) {
            drawChannel(graphics, 0, width, curveHeight, this.left, 0, 0, LEFT_COLOR, "L");
            drawChannel(graphics, curveHeight + GAP, width, curveHeight, this.right, 0, 0, RIGHT_COLOR, "R");
            return;
        }

        final var count = this.viewModel.readWaveform(this.left, this.right);
        final var start = findTrigger(this.left, this.right, count, this.displayFrames);

        drawChannel(graphics, 0, width, curveHeight, this.left, count, start, LEFT_COLOR, "L");
        drawChannel(graphics, curveHeight + GAP, width, curveHeight, this.right, count, start, RIGHT_COLOR, "R");
    }

    /// Finds the position the display starts drawing at.
    ///
    /// Without this the picture would be unusable: the repaint rate is not synchronized with the sound,
    /// so every picture would start at an arbitrary point of the wave and the curve would jump across
    /// the area. Starting at a rising zero crossing instead makes the wave stand still.
    ///
    /// The search runs on the sum of both channels, because a single channel falls silent when the sound
    /// is panned fully to the other side, while the sum always carries the full wave.
    ///
    /// A rich wave crosses zero several times per period, so the steepest crossing is taken. The partials
    /// of a note all start at phase zero, and where they meet there again, their slopes add up to the
    /// steepest one the wave can have. Taking the first crossing instead would let the picture jump
    /// between the crossings of a period, depending on where the samples happen to begin.
    ///
    /// The crossing is refined between the two samples enclosing it. Rounding to whole samples would
    /// leave the picture trembling by up to one sample, which is close to one pixel.
    ///
    /// @param left          the samples of the left channel
    /// @param right         the samples of the right channel
    /// @param count         the number of valid samples
    /// @param displayFrames the number of frames the picture covers
    /// @return the position to start drawing at, or 0 if there is no crossing to start from
    static double findTrigger(final float[] left, final float[] right, final int count, final int displayFrames) {
        final var last = count - displayFrames - 1;

        if (last <= 0) {
            return 0;
        }

        var trigger = 0d;
        var steepest = 0f;
        var previous = left[0] + right[0];
        for (var index = 0; index < last; index++) {
            final var current = left[index + 1] + right[index + 1];
            if (previous <= 0 && current > 0 && current - previous > steepest) {
                steepest = current - previous;
                trigger = index + (double) -previous / steepest;
            }
            previous = current;
        }

        return trigger;
    }

    /// Reads the signal at a fractional position.
    ///
    /// Interpolates with a cubic curve through four samples. A straight line between two samples would
    /// be off by about a tenth of a pixel at the highest tone, where a period covers only 11 samples.
    /// That error changes with the position of the sample grid and would therefore make the rounded
    /// pixel row flip back and forth between pictures.
    ///
    /// @param samples  the samples of the channel
    /// @param count    the number of valid samples
    /// @param position the position to read at
    /// @return the interpolated sample
    static float interpolate(final float[] samples, final int count, final double position) {
        final var index = (int) Math.floor(position);
        if (index < 0) {
            return samples[0];
        }
        if (index >= count - 1) {
            return samples[count - 1];
        }

        final var previous = samples[Math.max(index - 1, 0)];
        final var start = samples[index];
        final var end = samples[index + 1];
        final var next = samples[Math.min(index + 2, count - 1)];

        final var fraction = (float) (position - index);
        return start + 0.5f * fraction * (end - previous + fraction * (2 * previous - 5 * start + 4 * end - next
                + fraction * (3 * (start - end) + next - previous)));
    }

    /// Draws the samples of one channel.
    ///
    /// One pixel column can cover more than one sample, so the column shows the minimum and the maximum of
    /// the signal across it. Picking a single sample per column instead would undersample the signal and
    /// paint a misleading picture at high frequencies.
    ///
    /// The column is scanned at evenly spaced fractional positions rather than at the whole samples
    /// falling inside it. Whole samples would make the picture depend on where the start position sits
    /// between two samples, which changes from picture to picture and leaves the curve trembling by
    /// about a pixel. The fractional positions keep their distance to the start, so as long as the start
    /// is a fixed point of the wave the picture is identical every time.
    ///
    /// @param graphics the graphics to draw on
    /// @param top      the upper edge of the area
    /// @param width    the width of the area
    /// @param height   the height of the area
    /// @param samples  the samples of the channel
    /// @param count    the number of valid samples
    /// @param start    the position to start drawing at
    /// @param color    the color of the curve
    /// @param label    the label naming the channel
    private void drawChannel(final GraphicsContext graphics, final double top, final double width,
            final double height, final float[] samples, final int count, final double start, final Color color,
            final String label) {
        final var center = top + height / 2;
        final var scale = height / 2;

        graphics.setLineWidth(1);
        graphics.setStroke(GRID_COLOR);
        graphics.strokeLine(0, Math.floor(center) + 0.5, width, Math.floor(center) + 0.5);

        graphics.setFill(LABEL_COLOR);
        graphics.setTextAlign(TextAlignment.LEFT);
        graphics.fillText(label, LABEL_MARGIN, top + LABEL_MARGIN + graphics.getFont().getSize());

        if (count <= 1) {
            return;
        }

        final var step = (double) this.displayFrames / width;
        final var steps = Math.max((int) Math.ceil(step) + 1, 2);

        graphics.setStroke(color);

        for (var column = 0; column < width; column++) {
            final var from = start + column * step;

            var min = Float.MAX_VALUE;
            var max = -Float.MAX_VALUE;
            for (var sub = 0; sub <= steps; sub++) {
                final var value = interpolate(samples, count, from + step * sub / steps);
                min = Math.min(min, value);
                max = Math.max(max, value);
            }

            strokeVerticalLine(graphics, column, center - max * scale, center - min * scale);
        }
    }
}
