package name.ulbricht.synthesizer.view;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import name.ulbricht.synthesizer.Messages;

/// Draws every partial that currently sounds as a line at its own frequency, within the range of human
/// hearing from 20 Hz to 20 kHz.
///
/// The picture is not computed from the output but read from the synthesizer itself, which knows the
/// frequency and the level of every partial exactly. A transform of the output could not show the same:
/// with bins fine enough to separate the partials of the lowest key, its window would be longer than the
/// upper partials of a piano exist.
public final class SpectrumView extends CanvasView {

    /// Lowest frequency shown, in Hertz.
    private static final double MIN_FREQUENCY = 20;

    /// Highest frequency shown, in Hertz.
    private static final double MAX_FREQUENCY = 20000;

    /// Frequencies in Hertz that carry a grid line and a label.
    private static final double[] GRID_FREQUENCIES = { 100, 1000, 10000 };

    /// Distance between two grid lines of the level scale, in decibels.
    private static final double GRID_DECIBELS = 12;

    /// Width of the line drawn for a partial.
    private static final double PARTIAL_WIDTH = 2;

    /// Distance of a label from the edge of the area.
    private static final double LABEL_MARGIN = 4;

    /// Number of semitones an octave is divided into, which is how many hues the partials use.
    private static final int SEMITONES_PER_OCTAVE = 12;

    private MainViewModel viewModel;

    private int[] notes = new int[0];
    private double[] frequencies = new double[0];
    private double[] levels = new double[0];

    /// Creates a new spectrum view.
    public SpectrumView() {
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
    /// The scale is logarithmic, so every octave takes the same space. A linear one would push the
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
    protected void draw(final GraphicsContext graphics, final double width, final double height) {
        drawGrid(graphics, width, height);

        if (this.viewModel == null) {
            return;
        }

        final var count = this.viewModel.readSpectrum(this.notes, this.frequencies, this.levels);
        var empty = true;

        graphics.setLineWidth(PARTIAL_WIDTH);

        for (var index = 0; index < count; index++) {
            final var frequency = this.frequencies[index];
            if (frequency < MIN_FREQUENCY || frequency > MAX_FREQUENCY) {
                continue;
            }

            final var y = toY(this.levels[index], height);
            if (y >= height) {
                continue;
            }

            graphics.setStroke(toColor(this.notes[index]));
            strokeVerticalLine(graphics, toX(frequency, width), y, height);
            empty = false;
        }

        graphics.setLineWidth(1);

        if (empty) {
            drawHint(graphics, width, height);
        }
    }

    /// Draws the grid of both scales together with their labels.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param height   the height of the area
    private static void drawGrid(final GraphicsContext graphics, final double width, final double height) {
        graphics.setLineWidth(1);

        for (final var frequency : GRID_FREQUENCIES) {
            final var x = toX(frequency, width);

            graphics.setStroke(GRID_COLOR);
            strokeVerticalLine(graphics, x, 0, height);

            graphics.setFill(LABEL_COLOR);
            graphics.setTextAlign(TextAlignment.CENTER);
            graphics.fillText(toFrequencyLabel(frequency), x, height - LABEL_MARGIN);
        }

        graphics.setTextAlign(TextAlignment.LEFT);

        for (var decibels = 0d; decibels > FLOOR_DECIBELS; decibels -= GRID_DECIBELS) {
            final var y = Math.floor(decibels / FLOOR_DECIBELS * height) + 0.5;

            graphics.setStroke(GRID_COLOR);
            graphics.strokeLine(0, y, width, y);

            graphics.setFill(LABEL_COLOR);
            // Below its line, because the line at full scale runs along the upper edge
            graphics.fillText("%.0f dB".formatted(decibels), LABEL_MARGIN, y + graphics.getFont().getSize());
        }
    }

    /// Draws the hint shown while there is no partial to see.
    ///
    /// Without it an empty area looks like a defect rather than like silence.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param height   the height of the area
    private static void drawHint(final GraphicsContext graphics, final double width, final double height) {
        graphics.setFill(LABEL_COLOR);
        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.fillText(Messages.getString("view.hint"), width / 2, height / 2);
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
        return Color.hsb(hue, 0.7, 0.75);
    }

    /// Returns the label of a frequency on the grid.
    ///
    /// @param frequency the frequency in Hertz
    /// @return the label
    private static String toFrequencyLabel(final double frequency) {
        if (frequency >= 1000) {
            return "%.0f kHz".formatted(frequency / 1000);
        }

        return "%.0f Hz".formatted(frequency);
    }
}
