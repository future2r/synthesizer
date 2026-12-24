package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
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

/// Tests how a wheel is turned. It has 24 steps of 15 degrees in one turn.
class EndlessWheelTest {

    /// Distance of the pointer from the center.
    private static final double DISTANCE = 30;

    private final AtomicLong time = new AtomicLong();
    private final AtomicInteger steps = new AtomicInteger();
    private EndlessWheel wheel;

    @BeforeEach
    void createWheel() throws Exception {
        this.wheel = HeadlessToolkit.call(() -> {
            final var created = new EndlessWheel(this.time::get);
            created.setPageSteps(8);
            created.setOnTurned(this.steps::addAndGet);
            final var root = new StackPane(created);
            new Scene(root);
            root.applyCss();
            root.layout();
            return created;
        });
    }

    @Test
    void circlingWithTheMouseTurnsTheWheel() throws Exception {
        drag(0, 46, 1000);
        assertEquals(3, this.steps.get());
        assertEquals(46, this.wheel.getAngle(), 1e-6);

        drag(46, 0, 1000);
        assertEquals(0, this.steps.get());
        assertEquals(0, this.wheel.getAngle(), 1e-6);
    }

    @Test
    void wheelHasNoEnd() throws Exception {
        drag(0, 721, 10_000);
        assertEquals(48, this.steps.get());
        drag(0, -1081, 10_000);
        assertEquals(-24, this.steps.get());
    }

    @Test
    void fastWheelTakesMoreItemsPerStepOnlyIfItIsAccelerated() throws Exception {
        drag(0, 361, 400);
        assertEquals(24, this.steps.getAndSet(0));

        HeadlessToolkit.call(() -> {
            this.wheel.setAccelerated(true);
            return null;
        });
        drag(0, 361, 3000);
        assertEquals(24, this.steps.getAndSet(0));
        drag(0, 361, 720);
        final var fast = this.steps.getAndSet(0);
        assertTrue(fast > 36 && fast <= 48, "fast: " + fast);
        drag(0, 361, 400);
        final var fastest = this.steps.getAndSet(0);
        assertTrue(fastest > 72 && fastest <= 96, "fastest: " + fastest);

        // Whoever slows down hits every single item again
        drag(0, 361, 400);
        this.steps.set(0);
        drag(0, 46, 1000);
        assertEquals(3, this.steps.get());
    }

    @Test
    void crossingTheCenterDoesNotTurnTheWheel() throws Exception {
        HeadlessToolkit.call(() -> {
            final var center = getCenter();
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_PRESSED, center, center - DISTANCE, false);
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_DRAGGED, center, center - 2, false);
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_DRAGGED, center, center + DISTANCE, false);
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_RELEASED, center, center + DISTANCE, false);
            return null;
        });
        assertEquals(0, this.steps.get());
        assertEquals(0, this.wheel.getAngle());
    }

    @Test
    void fingerTurnsTheWheelOnce() throws Exception {
        HeadlessToolkit.call(() -> {
            // The system derives mouse events from the touch of a single finger
            final var center = getCenter();
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_PRESSED, 2, center, center - DISTANCE);
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_PRESSED, center, center - DISTANCE, true);
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_MOVED, 2, center + DISTANCE, center - 1);
            PointerEvents.mouse(this.wheel, MouseEvent.MOUSE_DRAGGED, center + DISTANCE, center - 1, true);
            assertEquals(5, this.steps.get());

            // A second finger does not interfere
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_PRESSED, 3, center, center - DISTANCE);
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_MOVED, 3, center - DISTANCE, center);
            assertEquals(5, this.steps.get());

            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_RELEASED, 2, center + DISTANCE, center);
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_MOVED, 2, center, center - DISTANCE);
            assertEquals(5, this.steps.get());
            return null;
        });
    }

    @Test
    void keysAndMouseWheelTurnTheWheelBySteps() throws Exception {
        key(KeyCode.UP);
        key(KeyCode.RIGHT);
        assertEquals(2, this.steps.get());
        assertEquals(30, this.wheel.getAngle(), 1e-9);
        key(KeyCode.DOWN);
        key(KeyCode.LEFT);
        assertEquals(0, this.steps.get());
        key(KeyCode.PAGE_UP);
        assertEquals(8, this.steps.get());
        key(KeyCode.PAGE_DOWN);
        assertEquals(0, this.steps.get());

        scroll(-40, false);
        assertEquals(-1, this.steps.get());
        // A touch pad sends parts of a notch
        scroll(20, false);
        assertEquals(-1, this.steps.get());
        scroll(20, false);
        assertEquals(0, this.steps.get());
        // A finger on the screen turns the wheel by its touches already
        scroll(40, true);
        assertEquals(0, this.steps.get());
    }

    @Test
    void screenReaderReadsAndTurnsTheWheel() throws Exception {
        HeadlessToolkit.call(() -> {
            this.wheel.setValueText("08 Piano");
            assertEquals("08 Piano", this.wheel.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            assertEquals(false, this.wheel.queryAccessibleAttribute(AccessibleAttribute.EDITABLE));

            this.wheel.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(1, this.steps.get());
            this.wheel.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(0, this.steps.get());
            return null;
        });
    }

    @Test
    void wheelIsLetGoWhenTheWindowLosesTheFocus() throws Exception {
        final var stage = HeadlessToolkit.call(() -> {
            final var created = new Stage();
            created.setScene(this.wheel.getScene());
            created.show();
            created.requestFocus();
            return created;
        });
        assertTrue(HeadlessToolkit.call(stage::isFocused));

        // The headless platform never takes the focus from a window, so the window loses the scene instead.
        // The release of the finger never arrives
        HeadlessToolkit.call(() -> {
            PointerEvents.touch(this.wheel, TouchEvent.TOUCH_PRESSED, 1, 0, 0);
            stage.setScene(new Scene(new StackPane()));
            return null;
        });
        drag(0, 46, 1000);
        assertEquals(3, this.steps.get());
        HeadlessToolkit.call(() -> {
            stage.hide();
            return null;
        });
    }

    /// Circles around the center with the mouse, with one event about every 10 milliseconds.
    private void drag(final double from, final double to, final int milliseconds) throws Exception {
        HeadlessToolkit.call(() -> {
            final var count = milliseconds / 10;
            mouse(MouseEvent.MOUSE_PRESSED, from);
            for (var index = 1; index <= count; index++) {
                this.time.addAndGet(10_000_000);
                mouse(MouseEvent.MOUSE_DRAGGED, from + (to - from) * index / count);
            }
            mouse(MouseEvent.MOUSE_RELEASED, to);
            return null;
        });
    }

    private void mouse(final EventType<MouseEvent> type, final double degrees) {
        final var angle = Math.toRadians(degrees);
        PointerEvents.mouse(this.wheel, type, getCenterX() + Math.sin(angle) * DISTANCE,
                getCenterY() - Math.cos(angle) * DISTANCE, false);
    }

    private double getCenter() {
        assertEquals(getCenterX(), getCenterY());
        return getCenterX();
    }

    private double getCenterX() {
        return this.wheel.localToScene(this.wheel.getWidth() / 2, 0).getX();
    }

    private double getCenterY() {
        return this.wheel.localToScene(0, this.wheel.getHeight() / 2).getY();
    }

    private void key(final KeyCode code) throws Exception {
        HeadlessToolkit.call(() -> {
            Event.fireEvent(this.wheel, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            return null;
        });
    }

    private void scroll(final double deltaY, final boolean direct) throws Exception {
        HeadlessToolkit.call(() -> {
            Event.fireEvent(this.wheel, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false,
                    direct, false, 0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                    ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
            return null;
        });
    }
}
