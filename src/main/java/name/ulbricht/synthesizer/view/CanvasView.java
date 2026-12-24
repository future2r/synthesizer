package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.function.LongSupplier;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.BlendMode;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.Messages;

/// Base of the views that draw their picture on a canvas, like the tube of an oscilloscope.
///
/// A canvas is used rather than nodes of the scene graph, because these pictures are redrawn as a whole
/// up to sixty times a second, and hundreds of nodes would be slower than one surface. A canvas does not
/// resize itself though, so it is wrapped in a region that gives it its size.
///
/// The picture consists of two layers. The lower one holds the grid, which is the same in every view, and
/// the labels in the margins around it. It is drawn only when it changes. The upper one holds the traces.
/// It is black where there are none and brightens the lower one, which allows the traces to glow after:
/// instead of being cleared, the layer is darkened a little before every picture.
public abstract class CanvasView extends Region {

    /// Number of columns of the grid.
    protected static final int COLUMNS = 10;

    /// Number of rows of the grid.
    protected static final int ROWS = 8;

    /// Width of the margin at the left of the grid in a view that has labels there.
    protected static final double LABELED_MARGIN = 24;

    /// Width of the margin at the left of the grid in a view that has no labels there.
    protected static final double NARROW_MARGIN = 2;

    /// Level drawn at the bottom edge, in decibels, which makes a row of the grid the half of an amplitude.
    ///
    /// The scale is logarithmic because a linear one would hide everything that matters: a partial with
    /// an amplitude of 0.05 would be a pixel above the axis, while the interesting range of a piano
    /// spans some 40 decibels. It also turns an exponential decay into an even slide, so a decay time
    /// can be read off the picture.
    protected static final double FLOOR_DECIBELS = -48;

    /// Color of the axes and the lines in the middle of the grid.
    protected static final Color AXIS_COLOR = Color.gray(1, 0.18);

    /// Color of the labels.
    protected static final Color LABEL_COLOR = Color.rgb(0xB2, 0xBE, 0xB7);

    /// Color of the first of two curves or panels, the green of a phosphor screen.
    protected static final Color PRIMARY_COLOR = Color.rgb(0x4D, 0xE8, 0x86);

    /// Color of the second of two curves or panels.
    protected static final Color SECONDARY_COLOR = Color.rgb(0xFF, 0xB4, 0x4A);

    /// Color of the other lines of the grid.
    private static final Color GRID_COLOR = Color.gray(1, 0.08);

    /// Number of semitones an octave is divided into, which is how many hues the notes use.
    private static final int SEMITONES_PER_OCTAVE = 12;

    /// Smallest area that is still worth drawing.
    private static final double MIN_AREA_SIZE = 16;

    private static final double TOP_MARGIN = 2;
    private static final double RIGHT_MARGIN = 2;

    /// Height of the margin below the grid.
    protected static final double BOTTOM_MARGIN = 16;

    private static final Font LABEL_FONT = Font.font(11);

    /// Distance of the baseline of a label from the lower edge of the grid.
    private static final double LABEL_BASELINE = 13;

    /// Time in nanoseconds after which a trace that is no longer drawn has faded to about a third.
    private static final double GLOW_TIME = 80e6;

    /// Shortest time in nanoseconds between two steps of the fading. The colors have 256 levels only, so
    /// smaller steps would be rounded to nothing on a fast display and leave dark traces standing.
    private static final long MIN_FADE_TIME = 14_000_000;

    /// Opacity of the shine around a trace.
    private static final double SHINE = 0.25;

    private final Canvas scale = new Canvas();
    private final Canvas traces = new Canvas();
    private final double leftMargin;
    private final boolean glowing;

    private LongSupplier clock = System::nanoTime;
    private long lastFade;
    /// Whether nothing has been drawn since the size changed.
    private boolean blank = true;
    /// How much of the previous picture has been taken away before the current one, from 0 to 1.
    private double faded = 1;

    /// Creates a view.
    ///
    /// @param leftMargin the width of the margin at the left of the grid
    /// @param glowing    `true` if the traces glow after, which requires the picture to be drawn all the time
    protected CanvasView(final double leftMargin, final boolean glowing) {
        this.leftMargin = leftMargin;
        this.glowing = glowing;
        getStyleClass().add("canvas-view");
        this.traces.setBlendMode(BlendMode.SCREEN);
        getChildren().addAll(this.scale, this.traces);
    }

    /// Replaces the clock the fading is measured with.
    ///
    /// @param clock returns the time in nanoseconds
    void setClock(final LongSupplier clock) {
        this.clock = clock;
    }

    /// Draws the traces again.
    ///
    /// Called by the animation timer for the views that show something moving, and on a change of their
    /// subject for the ones that do not.
    public void refresh() {
        final var width = getGridWidth();
        final var height = getGridHeight();
        if (width < MIN_AREA_SIZE || height < MIN_AREA_SIZE) {
            return;
        }

        this.faded = fade();

        final var graphics = this.traces.getGraphicsContext2D();
        graphics.setFill(Color.gray(0, this.faded));
        graphics.fillRect(0, 0, getWidth(), getHeight());

        graphics.save();
        // The default ends reach half the width of a line beyond it, which would lengthen the wide ones
        graphics.setLineCap(StrokeLineCap.BUTT);
        graphics.translate(this.leftMargin, TOP_MARGIN);
        graphics.setFont(LABEL_FONT);
        drawTraces(graphics, width, height);
        graphics.restore();
    }

    /// Draws the grid and its labels again.
    protected final void refreshScale() {
        final var width = getGridWidth();
        final var height = getGridHeight();
        if (width < MIN_AREA_SIZE || height < MIN_AREA_SIZE) {
            return;
        }

        final var graphics = this.scale.getGraphicsContext2D();

        // Clearing rather than filling leaves the background to the style sheet
        graphics.clearRect(0, 0, getWidth(), getHeight());

        graphics.save();
        graphics.translate(this.leftMargin, TOP_MARGIN);
        graphics.setFont(LABEL_FONT);
        if (hasGrid()) {
            drawGrid(graphics, width, height);
        }
        drawScale(graphics, width, height);
        graphics.restore();
    }

    @Override
    protected void layoutChildren() {
        for (final var canvas : new Canvas[] { this.scale, this.traces }) {
            canvas.setWidth(getWidth());
            canvas.setHeight(getHeight());
        }
        this.blank = true;

        refreshScale();
        refresh();
    }

    private double getGridWidth() {
        return Math.floor(getWidth() - this.leftMargin - RIGHT_MARGIN);
    }

    private double getGridHeight() {
        return Math.floor(getHeight() - TOP_MARGIN - BOTTOM_MARGIN);
    }

    /// Returns how much of the previous picture to take away.
    ///
    /// It follows from the time that has passed, so the traces glow equally long on every display.
    ///
    /// @return the share from 0 to 1
    private double fade() {
        final var now = this.clock.getAsLong();
        final var elapsed = now - this.lastFade;

        if (this.blank || !this.glowing) {
            this.blank = false;
            this.lastFade = now;
            return 1;
        }
        if (elapsed < MIN_FADE_TIME) {
            return 0;
        }

        this.lastFade = now;
        return 1 - Math.exp(-elapsed / GLOW_TIME);
    }

    /// Returns whether the picture has a grid. A view full of texts has none, because its lines would cross them.
    ///
    /// @return `true` unless overridden
    protected boolean hasGrid() {
        return true;
    }

    /// Draws the labels of the grid and everything else that stands still.
    ///
    /// The origin is the upper left corner of the grid; the labels stand in the margins around it.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the grid
    /// @param height   the height of the grid
    protected abstract void drawScale(GraphicsContext graphics, double width, double height);

    /// Draws the traces.
    ///
    /// The origin is the upper left corner of the grid.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the grid
    /// @param height   the height of the grid
    protected abstract void drawTraces(GraphicsContext graphics, double width, double height);

    /// Returns the color of the shine around a trace, to be drawn as a wider line below it.
    ///
    /// The shine adds up over the pictures, so it is the weaker the more of the previous one is left.
    ///
    /// @param color the color of the trace
    /// @return the color of the shine
    protected final Color toShine(final Color color) {
        return color.deriveColor(0, 1, 1, SHINE * this.faded);
    }

    /// Converts an amplitude into a fraction of the height.
    ///
    /// @param level the amplitude from 0 to 1
    /// @return 0 for full scale and 1 for [#FLOOR_DECIBELS] and everything below it
    protected static double toLevelFraction(final double level) {
        if (level <= 0) {
            return 1;
        }

        final var decibels = 20 * Math.log10(level);
        if (decibels <= FLOOR_DECIBELS) {
            return 1;
        }

        return decibels / FLOOR_DECIBELS;
    }

    /// Returns the color a note is drawn in.
    ///
    /// The hue follows the pitch class, so all octaves of one note share a color and the notes of a chord
    /// stay distinguishable.
    ///
    /// @param note the MIDI note number
    /// @return the color
    protected static Color toNoteColor(final int note) {
        final var hue = Math.floorMod(note, SEMITONES_PER_OCTAVE) * (360.0 / SEMITONES_PER_OCTAVE);
        return Color.hsb(hue, 0.6, 1);
    }

    /// Returns the time a column of the grid covers, the smallest of the usual steps 1, 2, 5, 10 and so on
    /// with which the whole grid covers at least the given time.
    ///
    /// @param time the time the grid has to cover, in seconds
    /// @return the time per column in seconds
    static double toTimePerColumn(final double time) {
        final var minimum = time / COLUMNS;
        final var power = Math.pow(10, Math.floor(Math.log10(minimum)));
        for (final var step : new int[] { 1, 2, 5 }) {
            // The tolerance keeps a rounding error from skipping a step that fits exactly
            if (step * power >= minimum * (1 - 1e-9)) {
                return step * power;
            }
        }
        return 10 * power;
    }

    /// Draws the time a column of the grid covers below its right end.
    ///
    /// @param graphics      the graphics to draw on
    /// @param width         the width of the grid
    /// @param height        the height of the grid
    /// @param timePerColumn the time in seconds
    protected static void drawTimePerColumn(final GraphicsContext graphics, final double width, final double height,
            final double timePerColumn) {
        final var format = NumberFormat.getNumberInstance();
        drawLabelBelow(graphics, Messages.getString("view.timePerColumn").formatted(
                format.format(timePerColumn * 1000)), width, height, TextAlignment.RIGHT);
    }

    /// Draws a label in the margin below the grid.
    ///
    /// @param graphics  the graphics to draw on
    /// @param text      the text
    /// @param x         the horizontal position
    /// @param height    the height of the grid
    /// @param alignment the side of the text the position refers to
    protected static void drawLabelBelow(final GraphicsContext graphics, final String text, final double x,
            final double height, final TextAlignment alignment) {
        graphics.setFill(LABEL_COLOR);
        graphics.setTextAlign(alignment);
        graphics.fillText(text, x, height + LABEL_BASELINE);
    }

    /// Draws a vertical line that covers whole pixels.
    ///
    /// A line of an odd width on a whole coordinate straddles two pixel columns at its edges, which come
    /// out pale, so it is offset by half a pixel.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the position of the line
    /// @param fromY    the upper end
    /// @param toY      the lower end
    protected static void strokeVerticalLine(final GraphicsContext graphics, final double x, final double fromY,
            final double toY) {
        final var pixel = Math.floor(x) + graphics.getLineWidth() % 2 / 2;
        graphics.strokeLine(pixel, fromY, pixel, toY);
    }

    /// Draws a horizontal line of one pixel across the grid.
    ///
    /// @param graphics the graphics to draw on
    /// @param y        the position of the line
    /// @param width    the width of the grid
    protected static void strokeHorizontalLine(final GraphicsContext graphics, final double y, final double width) {
        graphics.strokeLine(0, Math.floor(y) + 0.5, width, Math.floor(y) + 0.5);
    }

    /// Draws the lines of the grid.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the grid
    /// @param height   the height of the grid
    private static void drawGrid(final GraphicsContext graphics, final double width, final double height) {
        graphics.setLineWidth(1);
        for (var column = 0; column <= COLUMNS; column++) {
            graphics.setStroke(column % (COLUMNS / 2) == 0 ? AXIS_COLOR : GRID_COLOR);
            strokeVerticalLine(graphics, column * width / COLUMNS, 0, height);
        }
        for (var row = 0; row <= ROWS; row++) {
            graphics.setStroke(row % (ROWS / 2) == 0 ? AXIS_COLOR : GRID_COLOR);
            strokeHorizontalLine(graphics, row * height / ROWS, width);
        }
    }
}
