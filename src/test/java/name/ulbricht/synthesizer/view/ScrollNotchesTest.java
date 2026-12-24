package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.scene.input.ScrollEvent;

import org.junit.jupiter.api.Test;

/// Tests how the distances of the mouse wheel become notches.
class ScrollNotchesTest {

    @Test
    void notchIsIndependentOfTheSettingsOfTheSystem() {
        // Three lines per notch are the default, for which the distance is 40
        assertEquals(1, ScrollNotches.toNotches(wheel(40, 40), 1), 1e-9);
        assertEquals(-1, ScrollNotches.toNotches(wheel(-40 / 1.5, 40), 1.5), 1e-9);
        assertEquals(1, ScrollNotches.toNotches(wheel(67 / 1.25, 67), 1.25), 1e-9);
    }

    /// Creates the event of a mouse wheel on a system that scrolls by lines.
    private static ScrollEvent wheel(final double deltaY, final double multiplier) {
        return new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false, false, false, 0, deltaY,
                0, 0, multiplier, multiplier, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.LINES, 3, 0, null);
    }
}
