package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;

import org.junit.jupiter.api.Test;

/// Tests that the switch works by mouse and by touch, and switches only once.
class PushSwitchTest {

    @Test
    void touchSwitchesWhenTheFingerIsLifted() throws Exception {
        HeadlessToolkit.call(() -> {
            final var button = create();
            PointerEvents.touch(button, TouchEvent.TOUCH_PRESSED, 3, 20, 20);
            assertTrue(button.isArmed());
            assertFalse(button.isSelected());

            // Another finger changes nothing
            PointerEvents.touch(button, TouchEvent.TOUCH_PRESSED, 4, 20, 20);
            PointerEvents.touch(button, TouchEvent.TOUCH_RELEASED, 4, 20, 20);
            assertFalse(button.isSelected());

            PointerEvents.touch(button, TouchEvent.TOUCH_RELEASED, 3, 20, 20);
            assertTrue(button.isSelected());
            assertFalse(button.isArmed());
            return null;
        });
    }

    @Test
    void fingerThatLeavesTheSwitchLetsGo() throws Exception {
        HeadlessToolkit.call(() -> {
            final var button = create();
            PointerEvents.touch(button, TouchEvent.TOUCH_PRESSED, 1, 20, 20);
            PointerEvents.touch(button, TouchEvent.TOUCH_MOVED, 1, 300, 20);
            assertFalse(button.isArmed());
            PointerEvents.touch(button, TouchEvent.TOUCH_RELEASED, 1, 300, 20);
            assertFalse(button.isSelected());
            return null;
        });
    }

    @Test
    void onlyARealMouseSwitches() throws Exception {
        HeadlessToolkit.call(() -> {
            final var button = create();
            for (final var fromTouch : new boolean[] { true, false }) {
                PointerEvents.mouse(button, MouseEvent.MOUSE_ENTERED, 20, 20, fromTouch);
                PointerEvents.mouse(button, MouseEvent.MOUSE_PRESSED, 20, 20, fromTouch);
                PointerEvents.mouse(button, MouseEvent.MOUSE_RELEASED, 20, 20, fromTouch);
                assertEquals(!fromTouch, button.isSelected());
            }
            return null;
        });
    }

    private static PushSwitch create() {
        final var button = new PushSwitch();
        new Scene(new Group(button));
        button.resize(64, 96);
        button.applyCss();
        button.layout();
        return button;
    }
}
