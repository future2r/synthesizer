package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.converter.DefaultStringConverter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/// Tests stepping through the items of a display.
class SelectionDisplayTest {

    private static final String NEXT = ".increment-arrow-button";
    private static final String PREVIOUS = ".decrement-arrow-button";

    /// Time in milliseconds a held button is given to repeat its step.
    private static final long REPEAT_TIME = 10_000;

    private SelectionDisplay<String> display;

    @BeforeEach
    void createDisplay() throws Exception {
        this.display = HeadlessToolkit.call(() -> {
            final var created = new SelectionDisplay<String>();
            created.setItems(FXCollections.observableArrayList("a", "b", "c"), new DefaultStringConverter());
            final var root = new StackPane(created);
            new Scene(root);
            root.applyCss();
            root.layout();
            return created;
        });
    }

    @Test
    void mouseStepsThroughTheItems() throws Exception {
        click(NEXT);
        assertEquals("b", this.display.getValue());
        assertEquals("b", this.display.getEditor().getText());
        click(PREVIOUS);
        assertEquals("a", this.display.getValue());
    }

    @Test
    void firstItemFollowsTheLastOne() throws Exception {
        click(PREVIOUS);
        assertEquals("c", this.display.getValue());
        click(NEXT);
        assertEquals("a", this.display.getValue());
    }

    @Test
    void tapStepsOnce() throws Exception {
        HeadlessToolkit.call(() -> {
            // The system derives mouse events from the touch of a single finger
            final var button = this.display.lookup(NEXT);
            PointerEvents.touch(button, TouchEvent.TOUCH_PRESSED, 1, 5, 5);
            PointerEvents.mouse(button, MouseEvent.MOUSE_PRESSED, 5, 5, true);
            PointerEvents.touch(button, TouchEvent.TOUCH_RELEASED, 1, 5, 5);
            PointerEvents.mouse(button, MouseEvent.MOUSE_RELEASED, 5, 5, true);
            return null;
        });
        assertEquals("b", this.display.getValue());

        tap(PREVIOUS);
        assertEquals("a", this.display.getValue());
    }

    @Test
    void buttonLooksHeldUntilItIsReleased() throws Exception {
        mouse(NEXT, MouseEvent.MOUSE_PRESSED);
        assertTrue(isHeld(NEXT));
        assertFalse(isHeld(PREVIOUS));
        mouse(NEXT, MouseEvent.MOUSE_RELEASED);
        assertFalse(isHeld(NEXT));

        touch(PREVIOUS, TouchEvent.TOUCH_PRESSED);
        assertTrue(isHeld(PREVIOUS));
        assertFalse(isHeld(NEXT));
        touch(PREVIOUS, TouchEvent.TOUCH_RELEASED);
        assertFalse(isHeld(PREVIOUS));
    }

    @Test
    void heldFingerKeepsStepping() throws Exception {
        final var steps = countSteps();
        touch(NEXT, TouchEvent.TOUCH_PRESSED);
        waitForSteps(steps);

        touch(NEXT, TouchEvent.TOUCH_RELEASED);
        assertResting(steps);
    }

    @Test
    void heldMouseButtonKeepsStepping() throws Exception {
        final var steps = countSteps();
        mouse(NEXT, MouseEvent.MOUSE_PRESSED);
        waitForSteps(steps);

        mouse(NEXT, MouseEvent.MOUSE_RELEASED);
        assertResting(steps);
    }

    @Test
    void touchedButtonIsLetGoWhenTheWindowLosesTheFocus() throws Exception {
        assertLetGo(() -> touch(NEXT, TouchEvent.TOUCH_PRESSED));
        tap(NEXT);
        assertEquals("c", this.display.getValue());
    }

    @Test
    void clickedButtonIsLetGoWhenTheWindowLosesTheFocus() throws Exception {
        assertLetGo(() -> mouse(NEXT, MouseEvent.MOUSE_PRESSED));
        click(NEXT);
        assertEquals("c", this.display.getValue());
    }

    /// Presses a button whose release never arrives and takes the window away.
    private void assertLetGo(final Executable press) throws Exception {
        final var stage = HeadlessToolkit.call(() -> {
            final var created = new Stage();
            created.setScene(this.display.getScene());
            created.show();
            created.requestFocus();
            return created;
        });
        assertTrue(HeadlessToolkit.call(stage::isFocused));

        assertDoesNotThrow(press);
        // The headless platform never takes the focus from a window, so the window loses the scene instead
        HeadlessToolkit.call(() -> {
            stage.setScene(new Scene(new StackPane()));
            return null;
        });
        assertResting(countSteps());
        assertFalse(isHeld(NEXT));
        HeadlessToolkit.call(() -> {
            stage.hide();
            return null;
        });
    }

    private boolean isHeld(final String button) throws Exception {
        return HeadlessToolkit.call(() -> this.display.lookup(button).getPseudoClassStates()
                .contains(PseudoClass.getPseudoClass("held")));
    }

    /// Counts the steps from now on.
    private AtomicInteger countSteps() throws Exception {
        final var steps = new AtomicInteger();
        HeadlessToolkit.call(() -> {
            this.display.valueProperty().addListener(_ -> steps.incrementAndGet());
            return null;
        });
        return steps;
    }

    private static void waitForSteps(final AtomicInteger steps) throws Exception {
        final var deadline = System.currentTimeMillis() + REPEAT_TIME;
        while (steps.get() < 4) {
            assertTrue(System.currentTimeMillis() < deadline, "the step is not repeated");
            Thread.sleep(10);
        }
    }

    /// Checks that there are no more steps, for longer than it takes until the first one is repeated.
    private static void assertResting(final AtomicInteger steps) throws Exception {
        final var stopped = steps.get();
        Thread.sleep(700);
        assertEquals(stopped, steps.get());
    }

    private void click(final String button) throws Exception {
        mouse(button, MouseEvent.MOUSE_PRESSED);
        mouse(button, MouseEvent.MOUSE_RELEASED);
    }

    private void mouse(final String button, final EventType<MouseEvent> type) throws Exception {
        HeadlessToolkit.call(() -> {
            PointerEvents.mouse(this.display.lookup(button), type, 5, 5, false);
            return null;
        });
    }

    private void tap(final String button) throws Exception {
        touch(button, TouchEvent.TOUCH_PRESSED);
        touch(button, TouchEvent.TOUCH_RELEASED);
    }

    private void touch(final String button, final EventType<TouchEvent> type) throws Exception {
        HeadlessToolkit.call(() -> {
            PointerEvents.touch(this.display.lookup(button), type, 1, 5, 5);
            return null;
        });
    }
}
