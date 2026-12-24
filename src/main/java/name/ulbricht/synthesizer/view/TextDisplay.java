package name.ulbricht.synthesizer.view;

import javafx.beans.property.StringProperty;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;

/// A liquid crystal display with a small line of text above a large one.
///
/// A text too long for the display is shown smaller, down to a limit from which on it is cut off.
public final class TextDisplay extends Region {

    /// Smallest scale a text is shown with.
    private static final double MIN_SCALE = 0.6;

    private final Text upperLine = new Text();
    private final Text lowerLine = new Text();
    private final Rectangle visibleArea = new Rectangle();
    private final Pane content = new Pane(this.upperLine, this.lowerLine) {

        @Override
        protected void layoutChildren() {
            layoutLine(TextDisplay.this.upperLine, 0);
            layoutLine(TextDisplay.this.lowerLine, getHeight() / 2);
        }
    };

    /// Creates an empty display.
    public TextDisplay() {
        getStyleClass().add("text-display");
        this.upperLine.getStyleClass().add("upper-line");
        this.lowerLine.getStyleClass().add("lower-line");
        getChildren().setAll(this.content);
        this.content.setClip(this.visibleArea);
        this.visibleArea.widthProperty().bind(this.content.widthProperty());
        this.visibleArea.heightProperty().bind(this.content.heightProperty());
    }

    /// {@return the property for the text of the small upper line}
    public StringProperty upperTextProperty() {
        return this.upperLine.textProperty();
    }

    /// {@return the property for the text of the large lower line}
    public StringProperty lowerTextProperty() {
        return this.lowerLine.textProperty();
    }

    @Override
    protected void layoutChildren() {
        final var insets = getInsets();
        this.content.resizeRelocate(insets.getLeft(), insets.getTop(),
                getWidth() - insets.getLeft() - insets.getRight(), getHeight() - insets.getTop() - insets.getBottom());
    }

    /// Places a line at the left edge, vertically centered.
    ///
    /// @param line the line
    /// @param top  the upper edge of its half of the display
    private void layoutLine(final Text line, final double top) {
        final var available = this.content.getWidth();
        final var height = this.content.getHeight() / 2;
        final var bounds = line.getLayoutBounds();
        final var scale = bounds.getWidth() > available
                ? Math.max(available / bounds.getWidth(), MIN_SCALE)
                : 1;

        // A node is scaled around its center, which moves its left edge
        line.setScaleX(scale);
        line.setScaleY(scale);
        line.relocate(Math.round(-bounds.getWidth() * (1 - scale) / 2),
                Math.round(top + (height - bounds.getHeight()) / 2));
    }
}
