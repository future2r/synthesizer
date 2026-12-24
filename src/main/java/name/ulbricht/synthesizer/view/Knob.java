package name.ulbricht.synthesizer.view;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Skin;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.util.StringConverter;

/// A rotary knob, turned with the mouse, the wheel, a finger or the arrow keys.
///
/// Derived from [Slider], because a knob is a slider that merely looks different: range, steps, ticks and
/// what a screen reader is told are the same. A knob whose slider snaps to its ticks is a rotary switch.
///
/// The knob is turned by dragging up or to the right rather than by circling around its center, because a
/// circle is hard to follow with the mouse and hidden below the hand on a touch screen.
public final class Knob extends Slider {

    /// Distance in pixels the pointer is dragged to turn the knob through its whole range.
    private static final double DRAG_DISTANCE = 200;

    /// Identifier of the pointer while the mouse turns the knob; touch points are numbered from 1.
    private static final int MOUSE = 0;

    /// Identifier of the pointer while nothing turns the knob.
    private static final int NONE = -1;

    private final ObjectProperty<StringConverter<Double>> nameFormatter = new SimpleObjectProperty<>(this,
            "nameFormatter");

    private final ScrollNotches notches = new ScrollNotches();
    private int pointer = NONE;
    private double startPosition;
    private double startValue;

    /// Creates a knob.
    public Knob() {
        getStyleClass().setAll("knob");

        addEventHandler(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);

        addEventHandler(TouchEvent.TOUCH_PRESSED, this::onTouchPressed);
        addEventHandler(TouchEvent.TOUCH_MOVED, this::onTouchMoved);
        addEventHandler(TouchEvent.TOUCH_RELEASED, this::onTouchReleased);

        addEventHandler(ScrollEvent.SCROLL, this::onScroll);
        addEventHandler(KeyEvent.KEY_PRESSED, this::onKeyPressed);

        WindowFocus.onLost(this, () -> this.pointer = NONE);
    }

    /// {@return the property for what returns the name printed beside the label of a tick, `null` for no names}
    public ObjectProperty<StringConverter<Double>> nameFormatterProperty() {
        return this.nameFormatter;
    }

    /// {@return what returns the name printed beside the label of a tick, or `null` if there are no names}
    public StringConverter<Double> getNameFormatter() {
        return nameFormatterProperty().get();
    }

    /// Sets what returns the name printed beside the label of a tick.
    ///
    /// @param nameFormatter the converter, or `null` for no names
    public void setNameFormatter(final StringConverter<Double> nameFormatter) {
        nameFormatterProperty().set(nameFormatter);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new KnobSkin(this);
    }

    /// Starts to turn the knob.
    ///
    /// @param id       the identifier of the pointer
    /// @param position the position of the pointer along the direction of the drag
    private void startTurning(final int id, final double position) {
        if (this.pointer != NONE) {
            return;
        }

        this.pointer = id;
        this.startPosition = position;
        this.startValue = getValue();
        requestFocus();
    }

    /// Turns the knob to where the pointer has been dragged.
    ///
    /// The value follows from the whole distance and not from the last step, so that a knob that snaps
    /// does not swallow small movements.
    ///
    /// @param id       the identifier of the pointer
    /// @param position the position of the pointer along the direction of the drag
    private void turn(final int id, final double position) {
        if (this.pointer == id) {
            final var turned = (position - this.startPosition) / DRAG_DISTANCE;
            adjustValue(this.startValue + turned * (getMax() - getMin()));
        }
    }

    /// Lets go of the knob.
    ///
    /// @param id the identifier of the pointer
    private void stopTurning(final int id) {
        if (this.pointer == id) {
            this.pointer = NONE;
        }
    }

    /// Handles a pressed mouse button.
    ///
    /// @param event the mouse event
    private void onMousePressed(final MouseEvent event) {
        // The mouse events derived from a touch are ignored, because the touch itself turns the knob. That
        // way it can be turned while other fingers hold keys, for which no mouse events are derived.
        if (!event.isSynthesized() && event.getButton() == MouseButton.PRIMARY) {
            startTurning(MOUSE, toPosition(event.getSceneX(), event.getSceneY()));
        }
        event.consume();
    }

    /// Handles the mouse moving with a button pressed.
    ///
    /// @param event the mouse event
    private void onMouseDragged(final MouseEvent event) {
        if (!event.isSynthesized()) {
            turn(MOUSE, toPosition(event.getSceneX(), event.getSceneY()));
        }
        event.consume();
    }

    /// Handles a released mouse button.
    ///
    /// @param event the mouse event
    private void onMouseReleased(final MouseEvent event) {
        if (!event.isSynthesized() && event.getButton() == MouseButton.PRIMARY) {
            stopTurning(MOUSE);
        }
        event.consume();
    }

    /// Handles a finger touching the knob.
    ///
    /// @param event the touch event
    private void onTouchPressed(final TouchEvent event) {
        final var point = event.getTouchPoint();
        startTurning(point.getId(), toPosition(point.getSceneX(), point.getSceneY()));
        event.consume();
    }

    /// Handles a finger moving after it touched the knob.
    ///
    /// @param event the touch event
    private void onTouchMoved(final TouchEvent event) {
        final var point = event.getTouchPoint();
        turn(point.getId(), toPosition(point.getSceneX(), point.getSceneY()));
        event.consume();
    }

    /// Handles a finger leaving the knob.
    ///
    /// @param event the touch event
    private void onTouchReleased(final TouchEvent event) {
        stopTurning(event.getTouchPoint().getId());
        event.consume();
    }

    /// Handles the wheel, which turns the knob by one step per notch.
    ///
    /// @param event the scroll event
    private void onScroll(final ScrollEvent event) {
        final var turned = this.notches.take(event, this);
        for (var count = 0; count < Math.abs(turned); count++) {
            if (turned > 0) {
                increment();
            } else {
                decrement();
            }
        }
        event.consume();
    }

    /// Handles a key, with the same keys as a slider.
    ///
    /// @param event the key event
    private void onKeyPressed(final KeyEvent event) {
        switch (event.getCode()) {
            case UP, KP_UP, RIGHT, KP_RIGHT -> increment();
            case DOWN, KP_DOWN, LEFT, KP_LEFT -> decrement();
            case HOME -> adjustValue(getMin());
            case END -> adjustValue(getMax());
            default -> {
                return;
            }
        }
        event.consume();
    }

    /// Converts a position in the scene into the one along the direction of the drag: up and to the right
    /// both turn the knob clockwise.
    ///
    /// @param sceneX the horizontal position
    /// @param sceneY the vertical position
    /// @return the position along the drag
    private static double toPosition(final double sceneX, final double sceneY) {
        return sceneX - sceneY;
    }
}
