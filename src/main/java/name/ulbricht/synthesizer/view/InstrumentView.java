package name.ulbricht.synthesizer.view;

import java.util.List;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.Partial;

/// Draws what the selected instrument is made of.
///
/// Needs no audio at all: everything shown follows from the partials of the instrument. This is the view
/// to tune their values in, because it makes visible what the numbers mean.
public final class InstrumentView extends CanvasView {

    /// Gap between the two panels.
    private static final double GAP = 16;

    /// Distance of a label from the edge of a panel.
    private static final double LABEL_MARGIN = 4;

    /// Width of the bar drawn for a partial.
    private static final double BAR_WIDTH = 5;

    /// Number of points a decay curve is drawn with.
    private static final int CURVE_POINTS = 64;

    /// Decay time in seconds a partial that does not fade is drawn with.
    private static final double ENDLESS_DECAY_TIME = 1;

    private static final Color BAR_COLOR = Color.rgb(0x1F, 0x77, 0xB4);
    private static final Color CURVE_COLOR = Color.rgb(0xD9, 0x69, 0x1A);

    private Instrument instrument;

    /// Creates a new instrument view.
    public InstrumentView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
    }

    /// Sets the instrument to show.
    ///
    /// @param instrument the instrument
    public void setInstrument(final Instrument instrument) {
        this.instrument = instrument;
        refresh();
    }

    @Override
    protected void draw(final GraphicsContext graphics, final double width, final double height) {
        if (this.instrument == null) {
            return;
        }

        final var partials = this.instrument.getPartials();
        // One pixel is left for the axis below the lower panel
        final var panelHeight = (height - 1 - GAP) / 2;

        drawAmplitudes(graphics, 0, width, panelHeight, partials);
        drawDecays(graphics, panelHeight + GAP, width, panelHeight, partials);
    }

    /// Draws one bar per partial over its ratio to the fundamental.
    ///
    /// The ratio scale is linear, so a harmonic series shows up as an even comb and the partials of a
    /// bell as the irregular set they are.
    ///
    /// @param graphics the graphics to draw on
    /// @param top      the upper edge of the panel
    /// @param width    the width of the panel
    /// @param height   the height of the panel
    /// @param partials the partials of the instrument
    private static void drawAmplitudes(final GraphicsContext graphics, final double top, final double width,
            final double height, final List<Partial> partials) {
        drawFrame(graphics, top, width, height, Messages.getString("view.instrument.amplitudes"));

        var maxRatio = 1d;
        for (final var partial : partials) {
            maxRatio = Math.max(maxRatio, partial.ratio());
        }

        graphics.setLineWidth(BAR_WIDTH);
        graphics.setStroke(BAR_COLOR);

        for (final var partial : partials) {
            final var x = partial.ratio() / maxRatio * (width - BAR_WIDTH) + BAR_WIDTH / 2;
            final var y = top + toLevelFraction(partial.amplitude()) * height;

            if (y < top + height) {
                strokeVerticalLine(graphics, x, y, top + height);
            }
        }

        graphics.setLineWidth(1);
    }

    /// Draws one curve per partial showing how its amplitude falls over time.
    ///
    /// On a scale of decibels an exponential decay is a straight line, so a rule like `5 s / n^1.5` shows
    /// up as a fan and a partial that does not fade as a horizontal line. That is the whole difference
    /// between an organ and a piano, in one picture.
    ///
    /// @param graphics the graphics to draw on
    /// @param top      the upper edge of the panel
    /// @param width    the width of the panel
    /// @param height   the height of the panel
    /// @param partials the partials of the instrument
    private static void drawDecays(final GraphicsContext graphics, final double top, final double width,
            final double height, final List<Partial> partials) {
        var seconds = 0d;
        for (final var partial : partials) {
            seconds = Math.max(seconds, partial.decayTime());
        }

        // An instrument whose partials all hold has no time scale of its own, so a second is shown
        if (seconds <= 0) {
            seconds = ENDLESS_DECAY_TIME;
        }

        drawFrame(graphics, top, width, height,
                Messages.getString("view.instrument.decay").formatted(seconds));

        graphics.setLineWidth(1);
        graphics.setStroke(CURVE_COLOR);

        for (final var partial : partials) {
            graphics.beginPath();

            for (var point = 0; point <= CURVE_POINTS; point++) {
                final var time = seconds * point / CURVE_POINTS;
                final var x = width * point / CURVE_POINTS;
                final var y = top + toLevelFraction(levelAt(partial, time)) * height;

                if (point == 0) {
                    graphics.moveTo(x, y);
                } else {
                    graphics.lineTo(x, y);
                }
            }

            graphics.stroke();
        }
    }

    /// Returns the amplitude a partial has left after a while.
    ///
    /// @param partial the partial
    /// @param time    the time since the note started, in seconds
    /// @return the amplitude from 0 to 1
    private static double levelAt(final Partial partial, final double time) {
        if (partial.decayTime() <= 0) {
            return partial.amplitude();
        }

        // A decay time is the time until the partial has fallen by 60 decibels, so by a factor of 1000
        return partial.amplitude() * Math.pow(1000, -time / partial.decayTime());
    }

    /// Draws the axis and the caption of a panel.
    ///
    /// @param graphics the graphics to draw on
    /// @param top      the upper edge of the panel
    /// @param width    the width of the panel
    /// @param height   the height of the panel
    /// @param caption  the caption of the panel
    private static void drawFrame(final GraphicsContext graphics, final double top, final double width,
            final double height, final String caption) {
        graphics.setLineWidth(1);
        graphics.setStroke(GRID_COLOR);
        graphics.strokeLine(0, Math.floor(top + height) + 0.5, width, Math.floor(top + height) + 0.5);

        graphics.setFill(LABEL_COLOR);
        graphics.setTextAlign(TextAlignment.LEFT);
        graphics.fillText(caption, LABEL_MARGIN, top + LABEL_MARGIN + graphics.getFont().getSize());
    }
}
