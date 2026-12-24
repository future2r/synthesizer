package name.ulbricht.synthesizer.view;

import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Region;

/// A push button that switches something on and off, with a light in it that shows the state.
///
/// It handles touches itself, so that it can be pressed while other fingers hold keys, for which the system derives
/// no mouse events.
public final class PushSwitch extends ToggleButton {

    /// Stands for no finger pressing the switch.
    private static final int NONE = -1;

    private int finger = NONE;

    /// Creates a switch that is off.
    public PushSwitch() {
        getStyleClass().add("push-switch");
        final var light = new Region();
        light.getStyleClass().add("light");
        setGraphic(light);

        // The mouse events derived from a touch would press the switch a second time
        addEventFilter(MouseEvent.ANY, event -> {
            if (event.isSynthesized()) {
                event.consume();
            }
        });

        addEventHandler(TouchEvent.TOUCH_PRESSED, this::onTouchPressed);
        addEventHandler(TouchEvent.TOUCH_MOVED, this::onTouchMoved);
        addEventHandler(TouchEvent.TOUCH_RELEASED, this::onTouchReleased);

        WindowFocus.onLost(this, () -> {
            this.finger = NONE;
            disarm();
        });
    }

    private void onTouchPressed(final TouchEvent event) {
        if (this.finger == NONE) {
            this.finger = event.getTouchPoint().getId();
            requestFocus();
            arm();
        }
        event.consume();
    }

    private void onTouchMoved(final TouchEvent event) {
        if (this.finger == event.getTouchPoint().getId()) {
            // Leaving the switch lets go of it without switching
            if (isInside(event)) {
                arm();
            } else {
                disarm();
            }
        }
        event.consume();
    }

    private void onTouchReleased(final TouchEvent event) {
        if (this.finger == event.getTouchPoint().getId()) {
            this.finger = NONE;
            disarm();
            if (isInside(event)) {
                fire();
            }
        }
        event.consume();
    }

    private boolean isInside(final TouchEvent event) {
        final var point = event.getTouchPoint();
        return contains(sceneToLocal(point.getSceneX(), point.getSceneY()));
    }
}
