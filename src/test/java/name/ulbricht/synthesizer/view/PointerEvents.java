package name.ulbricht.synthesizer.view;

import java.util.List;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;

/// Sends the events of a mouse or a finger to a control.
final class PointerEvents {

    private PointerEvents() {
    }

    /// Sends an event of the primary mouse button.
    ///
    /// @param target    the node to send the event to
    /// @param type      the type of the event
    /// @param x         the horizontal position in the scene
    /// @param y         the vertical position in the scene
    /// @param fromTouch whether the event is one derived from a touch
    static void mouse(final Node target, final EventType<MouseEvent> type, final double x, final double y,
            final boolean fromTouch) {
        final var down = type != MouseEvent.MOUSE_RELEASED;
        Event.fireEvent(target, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1, false, false, false, false,
                down, false, false, fromTouch, false, true, new PickResult(target, x, y)));
    }

    /// Sends an event of one finger.
    ///
    /// @param target the node to send the event to
    /// @param type   the type of the event
    /// @param id     the identifier of the finger
    /// @param x      the horizontal position in the scene
    /// @param y      the vertical position in the scene
    static void touch(final Node target, final EventType<TouchEvent> type, final int id, final double x,
            final double y) {
        final var point = new TouchPoint(id, toState(type), x, y, x, y, target, new PickResult(target, x, y));
        Event.fireEvent(target, new TouchEvent(type, point, List.of(point), 0, false, false, false, false));
    }

    /// Sends a scroll event of a mouse wheel, a touch pad or a finger.
    ///
    /// @param target the node to send the event to
    /// @param deltaY the distance, 40 for one notch of a mouse wheel turned up
    /// @param direct whether a finger on the screen scrolls
    static void scroll(final Node target, final double deltaY, final boolean direct) {
        Event.fireEvent(target, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false,
                direct, false, 0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    private static TouchPoint.State toState(final EventType<TouchEvent> type) {
        if (type == TouchEvent.TOUCH_PRESSED) {
            return TouchPoint.State.PRESSED;
        }
        return type == TouchEvent.TOUCH_RELEASED ? TouchPoint.State.RELEASED : TouchPoint.State.MOVED;
    }
}
