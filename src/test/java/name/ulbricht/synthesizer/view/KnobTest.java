package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/// Tests how a knob is turned. Dragging it by 200 pixels turns it through its whole range.
class KnobTest {

    private Knob knob;

    @BeforeEach
    void createKnob() throws Exception {
        this.knob = HeadlessToolkit.call(() -> {
            final var created = new Knob();
            created.setMin(0);
            created.setMax(1);
            created.setMajorTickUnit(0.25);
            created.setBlockIncrement(0.05);
            created.setValue(0.5);
            final var root = new StackPane(created);
            new Scene(root);
            root.applyCss();
            root.layout();
            return created;
        });
    }

    @Test
    void draggingUpOrToTheRightTurnsTheKnobUp() throws Exception {
        mouse(MouseEvent.MOUSE_PRESSED, 100, 100, false);
        mouse(MouseEvent.MOUSE_DRAGGED, 100, 60, false);
        assertEquals(0.7, this.knob.getValue(), 1e-9);
        mouse(MouseEvent.MOUSE_DRAGGED, 120, 60, false);
        assertEquals(0.8, this.knob.getValue(), 1e-9);
        mouse(MouseEvent.MOUSE_DRAGGED, 100, 120, false);
        assertEquals(0.4, this.knob.getValue(), 1e-9);
    }

    @Test
    void knobStopsAtTheEndsOfItsRange() throws Exception {
        mouse(MouseEvent.MOUSE_PRESSED, 100, 500, false);
        mouse(MouseEvent.MOUSE_DRAGGED, 100, 0, false);
        assertEquals(1, this.knob.getValue());
        mouse(MouseEvent.MOUSE_DRAGGED, 100, 1000, false);
        assertEquals(0, this.knob.getValue());
    }

    @Test
    void fingerTurnsTheKnobOnce() throws Exception {
        touch(TouchEvent.TOUCH_PRESSED, 2, 100);
        mouse(MouseEvent.MOUSE_PRESSED, 100, 100, true);
        touch(TouchEvent.TOUCH_MOVED, 2, 80);
        mouse(MouseEvent.MOUSE_DRAGGED, 100, 80, true);
        assertEquals(0.6, this.knob.getValue(), 1e-9);

        // A second finger does not interfere
        touch(TouchEvent.TOUCH_PRESSED, 3, 100);
        touch(TouchEvent.TOUCH_MOVED, 3, 0);
        assertEquals(0.6, this.knob.getValue(), 1e-9);

        touch(TouchEvent.TOUCH_RELEASED, 2, 80);
        touch(TouchEvent.TOUCH_MOVED, 2, 0);
        assertEquals(0.6, this.knob.getValue(), 1e-9);
    }

    @Test
    void arrowKeysTurnTheKnobInSteps() throws Exception {
        key(KeyCode.UP);
        assertEquals(0.55, this.knob.getValue(), 1e-9);
        key(KeyCode.RIGHT);
        assertEquals(0.6, this.knob.getValue(), 1e-9);
        key(KeyCode.DOWN);
        key(KeyCode.LEFT);
        assertEquals(0.5, this.knob.getValue(), 1e-9);
        key(KeyCode.HOME);
        assertEquals(0, this.knob.getValue());
        key(KeyCode.END);
        assertEquals(1, this.knob.getValue());
    }

    @Test
    void wheelTurnsTheKnobByOneStepPerNotch() throws Exception {
        scroll(40, false);
        assertEquals(0.55, this.knob.getValue(), 1e-9);
        scroll(-40, false);
        assertEquals(0.5, this.knob.getValue(), 1e-9);

        // A touch pad sends parts of a notch
        scroll(20, false);
        assertEquals(0.5, this.knob.getValue(), 1e-9);
        scroll(20, false);
        assertEquals(0.55, this.knob.getValue(), 1e-9);

        // A finger on the screen turns the knob by its touches already
        scroll(40, true);
        assertEquals(0.55, this.knob.getValue(), 1e-9);
    }

    @Test
    void notchIsIndependentOfTheSettingsOfTheSystem() {
        // Three lines per notch are the default, for which the distance is 40
        assertEquals(1, Knob.toNotches(wheel(40, 40), 1), 1e-9);
        assertEquals(-1, Knob.toNotches(wheel(-40 / 1.5, 40), 1.5), 1e-9);
        assertEquals(1, Knob.toNotches(wheel(67 / 1.25, 67), 1.25), 1e-9);
    }

    @Test
    void rotarySwitchTakesItsPositionsOnly() throws Exception {
        HeadlessToolkit.call(() -> {
            this.knob.setMax(4);
            this.knob.setMajorTickUnit(1);
            this.knob.setMinorTickCount(0);
            this.knob.setBlockIncrement(1);
            this.knob.setSnapToTicks(true);
            this.knob.setValue(1);
            return null;
        });

        // One position is 50 pixels away from the next
        touch(TouchEvent.TOUCH_PRESSED, 1, 100);
        touch(TouchEvent.TOUCH_MOVED, 1, 80);
        assertEquals(1, this.knob.getValue());
        touch(TouchEvent.TOUCH_MOVED, 1, 60);
        assertEquals(2, this.knob.getValue());
        touch(TouchEvent.TOUCH_RELEASED, 1, 60);

        key(KeyCode.UP);
        assertEquals(3, this.knob.getValue());
    }

    @Test
    void knobIsLetGoWhenTheWindowLosesTheFocus() throws Exception {
        final var stage = HeadlessToolkit.call(() -> {
            final var created = new Stage();
            created.setScene(this.knob.getScene());
            created.show();
            created.requestFocus();
            return created;
        });
        assertTrue(HeadlessToolkit.call(stage::isFocused));

        // The headless platform never takes the focus from a window, so the window loses the scene instead.
        // The release of the first finger never arrives
        touch(TouchEvent.TOUCH_PRESSED, 1, 100);
        HeadlessToolkit.call(() -> {
            stage.setScene(new Scene(new StackPane()));
            return null;
        });
        touch(TouchEvent.TOUCH_MOVED, 1, 0);
        assertEquals(0.5, this.knob.getValue(), 1e-9);

        touch(TouchEvent.TOUCH_PRESSED, 2, 100);
        touch(TouchEvent.TOUCH_MOVED, 2, 80);
        assertEquals(0.6, this.knob.getValue(), 1e-9);
        HeadlessToolkit.call(() -> {
            stage.hide();
            return null;
        });
    }

    private void mouse(final EventType<MouseEvent> type, final double x, final double y,
            final boolean fromTouch) throws Exception {
        HeadlessToolkit.call(() -> {
            PointerEvents.mouse(this.knob, type, x, y, fromTouch);
            return null;
        });
    }

    private void touch(final EventType<TouchEvent> type, final int id, final double y)
            throws Exception {
        HeadlessToolkit.call(() -> {
            PointerEvents.touch(this.knob, type, id, 100, y);
            return null;
        });
    }

    private void key(final KeyCode code) throws Exception {
        HeadlessToolkit.call(() -> {
            Event.fireEvent(this.knob, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            return null;
        });
    }

    /// Creates the event of a wheel on a system that scrolls by lines.
    private static ScrollEvent wheel(final double deltaY, final double multiplier) {
        return new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false, false, false, 0, deltaY,
                0, 0, multiplier, multiplier, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.LINES, 3, 0, null);
    }

    private void scroll(final double deltaY, final boolean direct) throws Exception {
        HeadlessToolkit.call(() -> {
            Event.fireEvent(this.knob, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false,
                    direct, false, 0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                    ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
            return null;
        });
    }
}
