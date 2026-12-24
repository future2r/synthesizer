package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.Scene;

import org.junit.jupiter.api.Test;

/// Tests how the lines of a display fit into it.
class TextDisplayTest {

    @Test
    void longTextIsShownSmallerFromTheLeftEdgeOn() throws Exception {
        HeadlessToolkit.call(() -> {
            final var display = new TextDisplay();
            new Scene(display);
            display.resize(200, 60);

            display.upperTextProperty().set("Short");
            display.lowerTextProperty().set("Short");
            display.layout();
            final var upper = display.lookup(".upper-line");
            final var lower = display.lookup(".lower-line");
            assertEquals(1, upper.getScaleX());
            assertEquals(1, lower.getScaleX());

            // A few letters more than there is room for
            final var text = new StringBuilder("Short");
            while (lower.getLayoutBounds().getWidth() <= 230) {
                display.lowerTextProperty().set(text.append("m").toString());
            }
            display.layout();
            assertEquals(1, upper.getScaleX());
            assertTrue(lower.getScaleX() < 1);
            assertEquals(lower.getScaleX(), lower.getScaleY());
            assertEquals(0, lower.getBoundsInParent().getMinX(), 1);
            assertEquals(200, lower.getBoundsInParent().getMaxX(), 1);
            return null;
        });
    }
}
