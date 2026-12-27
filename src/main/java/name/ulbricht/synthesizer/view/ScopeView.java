package name.ulbricht.synthesizer.view;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.audio.Synthesizer;

/// Draws the samples that were written to the audio output, one curve per channel.
///
/// The picture shows the signal itself and not a signal recomputed from the settings, which is what
/// makes the amplitude ramps, the panning and a limited chord visible.
///
/// The time it covers follows the lowest partial that sounds, so that a low note shows whole periods and a
/// high one more than a dense band.
public final class ScopeView extends CanvasView {

    /// Smallest number of periods of the lowest partial the picture covers.
    private static final double MIN_PERIODS = 2.5;

    /// Time a column of the grid covers before anything has sounded, in seconds.
    private static final double DEFAULT_TIME_PER_COLUMN = 0.002;

    /// Rows of the grid between the axis of a channel and its full scale.
    private static final int ROWS_PER_SIDE = ROWS / 4;

    private static final double CURVE_WIDTH = 1.3;
    private static final double SHINE_WIDTH = 5;

    /// Distance of a label from the left edge of the grid.
    private static final double LABEL_MARGIN = 7;

    /// The samples of a channel together with the part of them the picture shows.
    ///
    /// @param samples the samples of the channel
    /// @param count   the number of valid samples
    /// @param start   the position to start drawing at
    /// @param step    the number of samples per pixel column
    private record Signal(float[] samples, int count, double start, double step) {

        /// Reads the signal at a fractional pixel column.
        ///
        /// @param column the column, counted from the left edge
        /// @return the interpolated sample
        float at(final double column) {
            return interpolate(this.samples, this.count, this.start + column * this.step);
        }
    }

    private MainViewModel viewModel;

    private float[] left = new float[0];
    private float[] right = new float[0];
    private double timePerColumn = DEFAULT_TIME_PER_COLUMN;

    /// Creates a new scope view.
    public ScopeView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
        super(LABELED_MARGIN, true);
    }

    /// Sets the view model to read the samples from.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.viewModel = viewModel;

        final var sampleFrames = viewModel.getSampleFrames();
        this.left = new float[sampleFrames];
        this.right = new float[sampleFrames];
    }

    /// {@return the time a column of the grid covers, in seconds}
    double getTimePerColumn() {
        return this.timePerColumn;
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        final var rowHeight = height / ROWS;

        graphics.setStroke(AXIS_COLOR);
        strokeHorizontalLine(graphics, ROWS_PER_SIDE * rowHeight, width);
        strokeHorizontalLine(graphics, (ROWS - ROWS_PER_SIDE) * rowHeight, width);

        drawTimePerColumn(graphics, width, height, this.timePerColumn);

        graphics.setTextAlign(TextAlignment.RIGHT);
        graphics.setTextBaseline(VPos.CENTER);
        graphics.setFill(PRIMARY_COLOR);
        graphics.fillText("L", -LABEL_MARGIN, ROWS_PER_SIDE * rowHeight);
        graphics.setFill(SECONDARY_COLOR);
        graphics.fillText("R", -LABEL_MARGIN, (ROWS - ROWS_PER_SIDE) * rowHeight);
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.viewModel == null) {
            return;
        }

        final var lowestFrequency = this.viewModel.readLowestFrequency();
        if (lowestFrequency > 0) {
            setTimePerColumn(toTimePerColumn(MIN_PERIODS / lowestFrequency));
        }

        // In silence the last scale stays, and any place to start from will do
        final var lookBack = this.viewModel.getLookBackFrames(
                lowestFrequency > 0 ? lowestFrequency : Double.POSITIVE_INFINITY);
        final var displayFrames = COLUMNS * this.timePerColumn * Synthesizer.SAMPLE_RATE;
        final var count = this.viewModel.readWaveform(this.left, this.right);
        final var start = findTrigger(this.left, this.right, count, (int) Math.ceil(displayFrames), lookBack);

        if (count <= 1) {
            return;
        }

        final var rowHeight = height / ROWS;
        final var amplitude = rowHeight * ROWS_PER_SIDE;
        final var step = displayFrames / width;
        drawChannel(graphics, new Signal(this.left, count, start, step), width, ROWS_PER_SIDE * rowHeight, amplitude,
                PRIMARY_COLOR);
        drawChannel(graphics, new Signal(this.right, count, start, step), width,
                (ROWS - ROWS_PER_SIDE) * rowHeight, amplitude, SECONDARY_COLOR);
    }

    /// Changes the time a column of the grid covers, together with the label showing it.
    ///
    /// @param timePerColumn the time in seconds
    private void setTimePerColumn(final double timePerColumn) {
        if (this.timePerColumn != timePerColumn) {
            this.timePerColumn = timePerColumn;
            refreshScale();
        }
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
    /// @param lookBack      the number of frames to search before the last position the picture fits at
    /// @return the position to start drawing at, or the earliest one searched if there is no crossing
    static double findTrigger(final float[] left, final float[] right, final int count, final int displayFrames,
            final int lookBack) {
        final var last = count - displayFrames - 1;

        if (last <= 0) {
            return 0;
        }

        // Older samples would show the past, such as the note before
        final var first = Math.max(last - lookBack, 0);
        var trigger = (double) first;
        var steepest = 0f;
        var previous = left[first] + right[first];
        for (var index = first; index < last; index++) {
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
    /// @param graphics  the graphics to draw on
    /// @param signal    the samples to draw
    /// @param width     the width of the area
    /// @param center    the position of the axis
    /// @param amplitude the height of full scale above the axis
    /// @param color     the color of the curve
    private void drawChannel(final GraphicsContext graphics, final Signal signal, final double width,
            final double center, final double amplitude, final Color color) {
        graphics.beginPath();
        graphics.moveTo(0, center - signal.at(0) * amplitude);
        for (var column = 0; column < width; column++) {
            addColumn(graphics, signal, column, center, amplitude);
        }

        graphics.setLineJoin(StrokeLineJoin.BEVEL);
        graphics.setStroke(toShine(color));
        graphics.setLineWidth(SHINE_WIDTH);
        graphics.stroke();
        graphics.setStroke(color);
        graphics.setLineWidth(CURVE_WIDTH);
        graphics.stroke();
    }

    /// Continues the curve across one pixel column.
    ///
    /// One pixel column can cover more than one sample, so the curve passes the minimum and the maximum of
    /// the signal across it, in the order they occur. Picking a single sample per column instead would
    /// undersample the signal and paint a misleading picture at high frequencies.
    ///
    /// The column is scanned at evenly spaced fractional positions rather than at the whole samples
    /// falling inside it. Whole samples would make the picture depend on where the start position sits
    /// between two samples, which changes from picture to picture and leaves the curve trembling by
    /// about a pixel. The fractional positions keep their distance to the start, so as long as the start
    /// is a fixed point of the wave the picture is identical every time.
    ///
    /// @param graphics  the graphics holding the path of the curve
    /// @param signal    the samples to draw
    /// @param column    the pixel column
    /// @param center    the position of the axis
    /// @param amplitude the height of full scale above the axis
    private static void addColumn(final GraphicsContext graphics, final Signal signal, final int column,
            final double center, final double amplitude) {
        final var positions = Math.max((int) Math.ceil(signal.step()), 2);
        var min = Float.MAX_VALUE;
        var max = -Float.MAX_VALUE;
        var minX = 0d;
        var maxX = 0d;
        for (var position = 1; position <= positions; position++) {
            final var x = column + (double) position / positions;
            final var value = signal.at(x);
            if (value < min) {
                min = value;
                minX = x;
            }
            if (value > max) {
                max = value;
                maxX = x;
            }
        }

        if (minX < maxX) {
            graphics.lineTo(minX, center - min * amplitude);
        }
        graphics.lineTo(maxX, center - max * amplitude);
        if (minX > maxX) {
            graphics.lineTo(minX, center - min * amplitude);
        }
    }
}
