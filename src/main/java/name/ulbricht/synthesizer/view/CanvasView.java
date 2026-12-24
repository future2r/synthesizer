package name.ulbricht.synthesizer.view;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.layout.Region;

/// Base of the views that draw their picture on a canvas.
///
/// A canvas is used rather than nodes of the scene graph, because these pictures are redrawn as a whole
/// up to sixty times a second, and hundreds of nodes would be slower than one surface. A canvas does not
/// resize itself though, so it is wrapped in a region that gives it its size.
public abstract class CanvasView extends Region {

    /// Smallest area that is still worth drawing.
    private static final double MIN_AREA_SIZE = 16;

    /// Level drawn at the bottom edge, in decibels.
    ///
    /// The scale is logarithmic because a linear one would hide everything that matters: a partial with
    /// an amplitude of 0.05 would be a pixel above the axis, while the interesting range of a piano
    /// spans some 40 decibels. It also turns an exponential decay into an even slide, so a decay time
    /// can be read off the picture.
    protected static final double FLOOR_DECIBELS = -60;

    /// Color of the axes and the grid.
    protected static final Color GRID_COLOR = Color.gray(1, 0.16);

    /// Color of the labels.
    protected static final Color LABEL_COLOR = Color.rgb(0xB2, 0xBE, 0xB7);

    /// Color of the first of two curves or panels, the green of a phosphor screen.
    protected static final Color PRIMARY_COLOR = Color.rgb(0x4D, 0xE8, 0x86);

    /// Color of the second of two curves or panels.
    protected static final Color SECONDARY_COLOR = Color.rgb(0xFF, 0xB4, 0x4A);

    private final Canvas canvas = new Canvas();

    /// Creates a view.
    protected CanvasView() {
        getStyleClass().add("canvas-view");
        getChildren().add(this.canvas);
    }

    /// Draws the picture again.
    ///
    /// Called by the animation timer for the views that show something moving, and on a change of their
    /// subject for the ones that do not.
    public void refresh() {
        final var width = getWidth();
        final var height = getHeight();
        if (width < MIN_AREA_SIZE || height < MIN_AREA_SIZE) {
            return;
        }

        final var graphics = this.canvas.getGraphicsContext2D();

        // Clearing rather than filling leaves the background to the style sheet
        graphics.clearRect(0, 0, width, height);

        draw(graphics, width, height);
    }

    @Override
    protected void layoutChildren() {
        this.canvas.setWidth(getWidth());
        this.canvas.setHeight(getHeight());

        refresh();
    }

    /// Draws the picture.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param height   the height of the area
    protected abstract void draw(GraphicsContext graphics, double width, double height);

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
}
