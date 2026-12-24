package name.ulbricht.synthesizer.view;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.ListSpinnerValueFactory;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.util.StringConverter;

/// A display showing the selected one of several items, with a button on each side to step through them.
///
/// Derived from [Spinner], which brings the buttons and the arrow keys along. After the last item
/// follows the first one again.
///
/// @param <T> the type of the items
public final class SelectionDisplay<T> extends Spinner<T> {

    /// Pseudo class of a button while the mouse or a finger holds it.
    ///
    /// The built-in `pressed` state is never set, because the events that would set it are consumed here.
    private static final PseudoClass HELD = PseudoClass.getPseudoClass("held");

    private static final String NEXT_BUTTON = "increment-arrow-button";
    private static final String PREVIOUS_BUTTON = "decrement-arrow-button";

    /// Identifier of the pointer while the mouse holds a button; touch points are numbered from 1.
    private static final int MOUSE = 0;

    /// Identifier of the pointer while nothing holds a button.
    private static final int NONE = -1;

    private final Timeline repeat = new Timeline();
    private int pointer = NONE;

    /// The button that is held, or `null` if there is none.
    private Node heldButton;

    /// Creates a display without any items.
    public SelectionDisplay() {
        getStyleClass().addAll("selection-display", STYLE_CLASS_SPLIT_ARROWS_HORIZONTAL);

        // The spinner itself knows the mouse only. The mouse events derived from a touch would do for a single
        // finger, but there are none while other fingers hold keys. So the touches are handled here, and
        // the derived events are kept from stepping twice. The mouse is handled here as well, because the
        // spinner would keep stepping if the release of the button got lost.
        addEventFilter(MouseEvent.ANY, this::onMouse);
        addEventFilter(TouchEvent.TOUCH_PRESSED, this::onTouchPressed);
        addEventFilter(TouchEvent.TOUCH_RELEASED, this::onTouchReleased);

        this.repeat.setCycleCount(Animation.INDEFINITE);
        sceneProperty().addListener(_ -> stopStepping());
        visibleProperty().addListener(_ -> stopStepping());
        WindowFocus.onLost(this, this::stopStepping);
    }

    /// Sets the items to select from and selects the first one.
    ///
    /// @param items     the items
    /// @param converter returns the text shown for an item
    public void setItems(final ObservableList<T> items, final StringConverter<T> converter) {
        final var factory = new ListSpinnerValueFactory<>(items);
        factory.setConverter(converter);
        factory.setWrapAround(true);
        setValueFactory(factory);
    }

    /// Handles the mouse pressing or releasing a button.
    ///
    /// @param event the mouse event
    private void onMouse(final MouseEvent event) {
        final var direction = getDirection(event);
        if (event.isSynthesized()) {
            if (direction != 0) {
                event.consume();
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_PRESSED && direction != 0) {
            startStepping(MOUSE, direction);
            event.consume();
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && this.pointer == MOUSE) {
            stopStepping();
            event.consume();
        }
    }

    /// Handles a finger touching a button.
    ///
    /// @param event the touch event
    private void onTouchPressed(final TouchEvent event) {
        final var direction = getDirection(event);
        if (direction != 0) {
            startStepping(event.getTouchPoint().getId(), direction);
            event.consume();
        }
    }

    /// Handles a finger leaving a button.
    ///
    /// @param event the touch event
    private void onTouchReleased(final TouchEvent event) {
        if (event.getTouchPoint().getId() == this.pointer) {
            stopStepping();
            event.consume();
        }
    }

    /// Steps at once, and repeatedly while the button is held.
    ///
    /// @param id        the identifier of the pointer
    /// @param direction 1 for the next item, -1 for the previous one
    private void startStepping(final int id, final int direction) {
        if (this.pointer != NONE) {
            return;
        }

        this.pointer = id;
        this.heldButton = lookup("." + (direction > 0 ? NEXT_BUTTON : PREVIOUS_BUTTON));
        this.heldButton.pseudoClassStateChanged(HELD, true);
        requestFocus();
        increment(direction);

        this.repeat.getKeyFrames().setAll(new KeyFrame(getRepeatDelay(), _ -> increment(direction)));
        this.repeat.setDelay(getInitialDelay());
        this.repeat.playFromStart();
    }

    /// Stops stepping.
    private void stopStepping() {
        this.repeat.stop();
        this.pointer = NONE;
        if (this.heldButton != null) {
            this.heldButton.pseudoClassStateChanged(HELD, false);
            this.heldButton = null;
        }
    }

    /// Returns the direction of the button an event happened on.
    ///
    /// @param event the event
    /// @return 1 for the next item, -1 for the previous one, or 0 if the event did not hit a button
    private int getDirection(final Event event) {
        var node = event.getTarget() instanceof Node target ? target : null;
        while (node != null && node != this) {
            if (node.getStyleClass().contains(NEXT_BUTTON)) {
                return 1;
            }
            if (node.getStyleClass().contains(PREVIOUS_BUTTON)) {
                return -1;
            }
            node = node.getParent();
        }
        return 0;
    }
}
