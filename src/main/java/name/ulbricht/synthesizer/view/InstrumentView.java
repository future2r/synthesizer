package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.List;
import java.util.stream.IntStream;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.Partial;

/// Draws what the selected instrument is made of: its partials in the upper half, and in the lower one the
/// course a note takes from the key going down until it has died away.
///
/// Needs no audio at all: everything shown follows from the partials and the envelope of the instrument.
/// This is the view to tune their values in, because it makes visible what the numbers mean.
public final class InstrumentView extends CanvasView {

    /// Row of the grid the bars of the partials stand on. The row below it holds the numbers.
    private static final int BAR_ROW = ROWS / 2 - 1;

    /// Width of the bar drawn for a partial and of the shine around it.
    private static final double BAR_WIDTH = 5;
    private static final double BAR_SHINE_WIDTH = 9;

    /// Smallest number of multiples of the fundamental the scale of the partials covers.
    private static final int MIN_MULTIPLES = 3;

    /// Distance of the baseline of a number from the lower edge of its row, relative to the height of the row.
    private static final double NUMBER_BASELINE = 0.2;

    /// Smallest gap between two numbers.
    private static final double RATIO_GAP = 2;

    /// Largest deviation from the multiples of the fundamental, relative to them, with which partials still
    /// count as the ones of a string.
    private static final double STRING_TOLERANCE = 0.05;

    /// Height of full scale in the lower half, relative to its height.
    private static final double FULL_SCALE = 0.88;

    /// Time in seconds the key is held down if the instrument does not fade.
    private static final double HOLD_TIME = 0.5;

    /// Part of the longest decay time the key is held down otherwise. By then even the partial that
    /// rings the longest has fallen by 20 decibels.
    private static final double HOLD_PART = 1.0 / 3;

    /// Number of points each part of the curve is drawn with.
    private static final int CURVE_POINTS = 100;

    private static final double CURVE_WIDTH = 1.6;
    private static final double CURVE_SHINE_WIDTH = 6;
    private static final double CURVE_FILL_OPACITY = 0.1;

    /// Distance of the label of the release from its line and from the upper edge.
    private static final double RELEASE_LABEL_MARGIN = 5;
    private static final double RELEASE_LABEL_BASELINE = 13;

    /// Part of the width from which on the label of the release stands at the left of its line.
    private static final double RELEASE_LABEL_TURN = 0.72;

    private static final double DASH_LENGTH = 3;

    private Instrument instrument;

    /// Creates a new instrument view.
    public InstrumentView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
        super(NARROW_MARGIN, false);
    }

    /// Sets the instrument to show.
    ///
    /// @param instrument the instrument
    public void setInstrument(final Instrument instrument) {
        this.instrument = instrument;
        refreshScale();
        refresh();
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        if (this.instrument == null) {
            return;
        }

        final var rowHeight = height / ROWS;
        final var partials = this.instrument.getPartials();

        graphics.setStroke(AXIS_COLOR);
        strokeHorizontalLine(graphics, BAR_ROW * rowHeight, width);

        graphics.setFill(LABEL_COLOR);
        drawRatios(graphics, width, (BAR_ROW + 1 - NUMBER_BASELINE) * rowHeight, partials);

        final var timePerColumn = getTimePerColumn(this.instrument);
        drawRelease(graphics, getHoldTime(partials) / (COLUMNS * timePerColumn) * width, width, height);
        drawTimePerColumn(graphics, width, height, timePerColumn);
    }

    /// Marks the moment the key is released with a dashed line and its label.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the position of the moment
    /// @param width    the width of the area
    /// @param height   the height of the area, of which the line takes the lower half
    private static void drawRelease(final GraphicsContext graphics, final double x, final double width,
            final double height) {
        final var labelAtLeft = x > width * RELEASE_LABEL_TURN;
        graphics.setTextAlign(labelAtLeft ? TextAlignment.RIGHT : TextAlignment.LEFT);
        graphics.fillText(Messages.getString("view.instrument.release"),
                labelAtLeft ? x - RELEASE_LABEL_MARGIN : x + RELEASE_LABEL_MARGIN,
                height / 2 + RELEASE_LABEL_BASELINE);

        graphics.setStroke(LABEL_COLOR);
        graphics.setLineDashes(DASH_LENGTH);
        strokeVerticalLine(graphics, x, height / 2, height);
        graphics.setLineDashes();
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.instrument == null) {
            return;
        }

        drawPartials(graphics, width, BAR_ROW * height / ROWS, this.instrument.getPartials());
        drawCourse(graphics, width, height, this.instrument);
    }

    /// Draws the ratio of every partial below its bar, except where it would run into the one before.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param y        the position of the baseline
    /// @param partials the partials of the instrument
    private static void drawRatios(final GraphicsContext graphics, final double width, final double y,
            final List<Partial> partials) {
        final var labels = toRatioLabels(partials);
        graphics.setTextAlign(TextAlignment.CENTER);

        var end = Double.NEGATIVE_INFINITY;
        for (var index = 0; index < labels.size(); index++) {
            final var text = new Text(labels.get(index));
            text.setFont(graphics.getFont());
            final var halfWidth = text.getLayoutBounds().getWidth() / 2;
            final var x = toX(partials.get(index).ratio(), partials, width);
            if (x - halfWidth >= end + RATIO_GAP) {
                graphics.fillText(labels.get(index), x, y);
                end = x + halfWidth;
            }
        }
    }

    /// Returns the texts below the bars, which are the ratios to the fundamental with one decimal place at most.
    ///
    /// The partials of a stiff string lie slightly above the multiples of the fundamental. They get the number
    /// of the multiple they stem from, because the deviation is too small to be read as a value of its own.
    ///
    /// @param partials the partials of the instrument
    /// @return one text per partial
    static List<String> toRatioLabels(final List<Partial> partials) {
        final var string = IntStream.range(0, partials.size())
                .allMatch(index -> Math.abs(partials.get(index).ratio() / (index + 1) - 1) < STRING_TOLERANCE);
        final var format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(1);
        return IntStream.range(0, partials.size())
                .mapToObj(index -> format.format(string ? index + 1 : partials.get(index).ratio()))
                .toList();
    }

    /// Draws one bar per partial over its ratio to the fundamental.
    ///
    /// The scale is linear, so the bars of a string stand at equal distances and the ones of a bell do not.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param height   the height of the area
    /// @param partials the partials of the instrument
    private void drawPartials(final GraphicsContext graphics, final double width, final double height,
            final List<Partial> partials) {
        final var loudest = partials.stream().mapToDouble(Partial::amplitude).max().orElse(1);

        for (final var partial : partials) {
            final var x = toX(partial.ratio(), partials, width);
            final var y = toLevelFraction(partial.amplitude() / loudest) * height;
            if (y < height) {
                graphics.setStroke(toShine(PRIMARY_COLOR));
                graphics.setLineWidth(BAR_SHINE_WIDTH);
                strokeVerticalLine(graphics, x, y, height);
                graphics.setStroke(PRIMARY_COLOR);
                graphics.setLineWidth(BAR_WIDTH);
                strokeVerticalLine(graphics, x, y, height);
            }
        }
    }

    /// Draws how loud a note is from the key going down until it has died away.
    ///
    /// The amplitudes of the partials are added up, so a piano falls steeply at first, while all of them
    /// sound, and slowly later on, when only the low ones are left.
    ///
    /// @param graphics   the graphics to draw on
    /// @param width      the width of the area
    /// @param height     the height of the area, of which the curve takes the lower half
    /// @param instrument the instrument
    private void drawCourse(final GraphicsContext graphics, final double width, final double height,
            final Instrument instrument) {
        final var attackTime = instrument.getEnvelope().attackTime();
        final var holdTime = getHoldTime(instrument.getPartials());
        final var endTime = holdTime + instrument.getEnvelope().releaseTime();
        final var pixelsPerSecond = width / (COLUMNS * getTimePerColumn(instrument));
        final var fullScale = height / 2 * FULL_SCALE;

        graphics.beginPath();
        graphics.moveTo(0, height);
        // Every part gets points of its own, so that the corners between them stay sharp
        final var corners = new double[] { 0, attackTime, holdTime, endTime };
        for (var part = 1; part < corners.length; part++) {
            for (var point = 1; point <= CURVE_POINTS; point++) {
                final var time = corners[part - 1] + (corners[part] - corners[part - 1]) * point / CURVE_POINTS;
                graphics.lineTo(time * pixelsPerSecond, height - getLoudness(instrument, holdTime, time) * fullScale);
            }
        }

        graphics.setFill(SECONDARY_COLOR.deriveColor(0, 1, 1, CURVE_FILL_OPACITY));
        graphics.fill();
        graphics.setStroke(toShine(SECONDARY_COLOR));
        graphics.setLineWidth(CURVE_SHINE_WIDTH);
        graphics.stroke();
        graphics.setStroke(SECONDARY_COLOR);
        graphics.setLineWidth(CURVE_WIDTH);
        graphics.stroke();
    }

    /// Returns how loud a note is at a moment.
    ///
    /// @param instrument the instrument
    /// @param holdTime   the time the key is held down, in seconds
    /// @param time       the time since the key went down, in seconds
    /// @return the sum of the amplitudes of the partials relative to the one they start with, from 0 to 1
    static double getLoudness(final Instrument instrument, final double holdTime, final double time) {
        final var envelope = instrument.getEnvelope();
        final var level = Math.min(time / envelope.attackTime(), 1)
                * Math.clamp(1 - (time - holdTime) / envelope.releaseTime(), 0, 1);

        var sum = 0d;
        var initialSum = 0d;
        for (final var partial : instrument.getPartials()) {
            // A decay time is the time until the partial has fallen by 60 decibels, so by a factor of 1000
            sum += partial.decayTime() > 0
                    ? partial.amplitude() * Math.pow(1000, -time / partial.decayTime())
                    : partial.amplitude();
            initialSum += partial.amplitude();
        }
        return level * sum / initialSum;
    }

    /// Returns how long the key is held down in the picture, long enough to see how the instrument fades.
    ///
    /// @param partials the partials of the instrument
    /// @return the time in seconds
    static double getHoldTime(final List<Partial> partials) {
        final var decayTime = partials.stream().mapToDouble(Partial::decayTime).max().orElse(0);
        return decayTime > 0 ? decayTime * HOLD_PART : HOLD_TIME;
    }

    private static double getTimePerColumn(final Instrument instrument) {
        return toTimePerColumn(getHoldTime(instrument.getPartials()) + instrument.getEnvelope().releaseTime());
    }

    /// Returns the number of multiples of the fundamental the scale of the partials covers.
    ///
    /// @param partials the partials of the instrument
    /// @return the number
    private static int getMultiples(final List<Partial> partials) {
        final var highest = partials.stream().mapToDouble(Partial::ratio).max().orElse(1);
        return Math.max((int) Math.round(highest), MIN_MULTIPLES);
    }

    /// Converts a ratio to the fundamental into a position across the area.
    ///
    /// @param ratio    the ratio
    /// @param partials the partials of the instrument
    /// @param width    the width of the area
    /// @return the position, half a multiple away from the right edge for the last number
    static double toX(final double ratio, final List<Partial> partials, final double width) {
        return ratio / (getMultiples(partials) + 0.5) * width;
    }
}
