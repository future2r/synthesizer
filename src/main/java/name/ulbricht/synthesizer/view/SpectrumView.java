package name.ulbricht.synthesizer.view;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

/// Draws every partial that currently sounds as a line at its own frequency, over the ten octaves
/// up to 16 kHz.
///
/// The picture is not computed from the output but read from the synthesizer itself, which knows the
/// frequency and the level of every partial exactly. A transform of the output could not show the same:
/// with bins fine enough to separate the partials of the lowest key, its window would be longer than the
/// upper partials of a piano exist.
public final class SpectrumView extends CanvasView {

    /// Highest frequency shown, in Hertz.
    private static final double MAX_FREQUENCY = 16000;

    /// Lowest frequency shown, in Hertz, which makes a column of the grid an octave.
    private static final double MIN_FREQUENCY = MAX_FREQUENCY / (1 << COLUMNS);

    /// Number of columns and rows between two labels.
    private static final int LABEL_DISTANCE = 2;

    /// Width of the line drawn for a partial.
    private static final double PARTIAL_WIDTH = 2;

    /// Width of the shine around it.
    private static final double SHINE_WIDTH = 6;

    /// Distance of a label from the left edge of the grid.
    private static final double LABEL_MARGIN = 5;

    /// Number of semitones an octave is divided into, which is how many hues the partials use.
    private static final int SEMITONES_PER_OCTAVE = 12;

    private MainViewModel viewModel;

    private int[] notes = new int[0];
    private double[] frequencies = new double[0];
    private double[] levels = new double[0];

    /// Creates a new spectrum view.
    public SpectrumView() {
        super(LABELED_MARGIN, true);

        // A public constructor without arguments is required, because the FXML loader creates the view
    }

    /// Sets the view model to read the partials from.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.viewModel = viewModel;

        final var capacity = viewModel.getSpectrumCapacity();
        this.notes = new int[capacity];
        this.frequencies = new double[capacity];
        this.levels = new double[capacity];
    }

    /// Converts a frequency into a position across the area.
    ///
    /// The scale is logarithmic, so every octave takes a column of the grid. A linear one would push the
    /// lowest five octaves of the keyboard into the leftmost tenth of the width.
    ///
    /// @param frequency the frequency in Hertz
    /// @param width     the width of the area
    /// @return the position from 0 at [#MIN_FREQUENCY] to the width at [#MAX_FREQUENCY]
    static double toX(final double frequency, final double width) {
        final var fraction = Math.log(frequency / MIN_FREQUENCY) / Math.log(MAX_FREQUENCY / MIN_FREQUENCY);
        return fraction * width;
    }

    /// Converts an amplitude into a position down the area.
    ///
    /// @param level  the amplitude from 0 to 1
    /// @param height the height of the area
    /// @return the position from 0 at full scale to the height at the floor
    static double toY(final double level, final double height) {
        return toLevelFraction(level) * height;
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.viewModel == null) {
            return;
        }

        final var count = this.viewModel.readSpectrum(this.notes, this.frequencies, this.levels);

        for (var index = 0; index < count; index++) {
            final var frequency = this.frequencies[index];
            if (frequency < MIN_FREQUENCY || frequency > MAX_FREQUENCY) {
                continue;
            }

            final var y = toY(this.levels[index], height);
            if (y >= height) {
                continue;
            }

            final var x = toX(frequency, width);
            final var color = toColor(this.notes[index]);
            graphics.setStroke(toShine(color));
            graphics.setLineWidth(SHINE_WIDTH);
            strokeVerticalLine(graphics, x, y, height);
            graphics.setStroke(color);
            graphics.setLineWidth(PARTIAL_WIDTH);
            strokeVerticalLine(graphics, x, y, height);
        }
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        for (var column = LABEL_DISTANCE; column < COLUMNS; column += LABEL_DISTANCE) {
            drawLabelBelow(graphics, toFrequencyLabel(MIN_FREQUENCY * (1 << column)), column * width / COLUMNS, height,
                    TextAlignment.CENTER);
        }
        drawLabelBelow(graphics, toFrequencyLabel(MAX_FREQUENCY) + " Hz", width, height, TextAlignment.RIGHT);

        graphics.setTextAlign(TextAlignment.RIGHT);
        graphics.setTextBaseline(VPos.TOP);
        graphics.fillText("dB", -LABEL_MARGIN, 0);
        graphics.setTextBaseline(VPos.CENTER);
        for (var row = LABEL_DISTANCE; row < ROWS; row += LABEL_DISTANCE) {
            graphics.fillText("%.0f".formatted(FLOOR_DECIBELS * row / ROWS), -LABEL_MARGIN, row * height / ROWS);
        }
    }

    /// Returns the color the partials of a note are drawn in.
    ///
    /// The hue follows the pitch class, so all octaves of one note share a color and the partials of a
    /// chord stay distinguishable.
    ///
    /// @param note the MIDI note number
    /// @return the color
    private static Color toColor(final int note) {
        final var hue = Math.floorMod(note, SEMITONES_PER_OCTAVE) * (360.0 / SEMITONES_PER_OCTAVE);
        return Color.hsb(hue, 0.6, 1);
    }

    /// Returns the label of a frequency on the grid.
    ///
    /// @param frequency the frequency in Hertz
    /// @return the label
    private static String toFrequencyLabel(final double frequency) {
        return frequency >= 1000 ? "%.0fk".formatted(frequency / 1000) : "%.0f".formatted(frequency);
    }
}
