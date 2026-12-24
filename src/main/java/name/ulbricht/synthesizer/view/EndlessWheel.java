package name.ulbricht.synthesizer.view;

import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Line;

/// A wheel that turns without an end and reports its steps.
///
/// The wheel knows nothing about what it selects, just like the one of a device: it only tells how many steps
/// it has been turned. It is turned by circling around its center with the mouse or a finger, and by the
/// mouse wheel or the keys.
public final class EndlessWheel extends Region {

    private static final double DEFAULT_RADIUS = 46;
    private static final int DEFAULT_STEPS_PER_TURN = 24;

    /// Width of the ring around the disc.
    private static final double RIM = 2;

    /// Number of the grooves around the edge and their length.
    private static final int GROOVES = 48;
    private static final double GROOVE_LENGTH = 3;

    /// Radius of the dent for the finger and its distance from the center, relative to the radius.
    private static final double DENT_RADIUS = 0.22;
    private static final double DENT_DISTANCE = 0.6;

    /// Radius around the center, relative to the one of the wheel, in which the direction of the pointer
    /// changes too wildly to follow it.
    private static final double DEAD_ZONE = 0.15;

    /// Speeds in degrees per second from which on a fast wheel takes more than one item per step, and how many.
    private static final double FAST_SPEED = 350;
    private static final int FAST_FACTOR = 2;
    private static final double FASTEST_SPEED = 700;
    private static final int FASTEST_FACTOR = 4;

    /// Time in nanoseconds after which an older speed counts for about a third only.
    private static final double SPEED_MEMORY = 45e6;

    /// Identifier of the pointer while the mouse turns the wheel; touch points are numbered from 1.
    private static final int MOUSE = 0;

    /// Identifier of the pointer while nothing turns the wheel.
    private static final int NONE = -1;

    private final BooleanProperty accelerated = new SimpleBooleanProperty(this, "accelerated");

    private final StringProperty valueText = new SimpleStringProperty(this, "valueText", "");

    private final LongSupplier clock;
    private final ScrollNotches notches = new ScrollNotches();
    private final Region rim = new Region();
    private final Region disc = new Region();
    private final Pane marks = new Pane();

    private double radius = DEFAULT_RADIUS;
    private int stepsPerTurn = DEFAULT_STEPS_PER_TURN;
    private int pageSteps = 1;
    private IntConsumer onTurned = _ -> {
    };

    private int pointer = NONE;
    /// Direction of the pointer in degrees, not a number while it is too close to the center.
    private double direction;
    /// The part of a step the wheel has been turned without completing it, in degrees.
    private double rest;
    private double speed;
    private long lastTime;

    /// Creates a wheel.
    public EndlessWheel() {
        this(System::nanoTime);
    }

    /// Creates a wheel that measures its speed with another clock.
    ///
    /// @param clock returns the time in nanoseconds
    EndlessWheel(final LongSupplier clock) {
        this.clock = clock;

        getStyleClass().add("endless-wheel");
        this.rim.getStyleClass().add("rim");
        this.disc.getStyleClass().add("disc");
        setFocusTraversable(true);
        setAccessibleRole(AccessibleRole.SPINNER);
        this.valueText.addListener(_ -> notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE_STRING));

        getChildren().setAll(this.rim, this.disc, this.marks);
        createMarks();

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

    /// Creates the grooves and the dent, which turn with the wheel.
    private void createMarks() {
        final var size = 2 * this.radius;
        this.marks.getChildren().clear();
        this.marks.resize(size, size);

        for (var index = 0; index < GROOVES; index++) {
            final var angle = 2 * Math.PI * index / GROOVES;
            final var inner = this.radius - GROOVE_LENGTH;
            final var groove = new Line(this.radius + Math.sin(angle) * inner, this.radius - Math.cos(angle) * inner,
                    this.radius + Math.sin(angle) * this.radius, this.radius - Math.cos(angle) * this.radius);
            groove.getStyleClass().add("groove");
            this.marks.getChildren().add(groove);
        }

        final var dent = new Region();
        dent.getStyleClass().add("dent");
        dent.setManaged(false);
        final var dentRadius = this.radius * DENT_RADIUS;
        dent.resizeRelocate(this.radius - dentRadius, this.radius * (1 - DENT_DISTANCE) - dentRadius,
                2 * dentRadius, 2 * dentRadius);
        this.marks.getChildren().add(dent);
        requestLayout();
    }

    /// {@return the radius of the wheel in pixels}
    public double getRadius() {
        return this.radius;
    }

    /// Sets the radius of the wheel.
    ///
    /// @param radius the radius in pixels
    public void setRadius(final double radius) {
        this.radius = radius;
        createMarks();
    }

    /// {@return the number of steps in one turn}
    public int getStepsPerTurn() {
        return this.stepsPerTurn;
    }

    /// Sets the number of steps in one turn.
    ///
    /// @param stepsPerTurn the number of steps
    public void setStepsPerTurn(final int stepsPerTurn) {
        this.stepsPerTurn = stepsPerTurn;
    }

    /// {@return the number of steps the page keys turn the wheel by}
    public int getPageSteps() {
        return this.pageSteps;
    }

    /// Sets the number of steps the page keys turn the wheel by.
    ///
    /// @param pageSteps the number of steps
    public void setPageSteps(final int pageSteps) {
        this.pageSteps = pageSteps;
    }

    /// {@return the property for whether turning the wheel quickly takes several items per step}
    public BooleanProperty acceleratedProperty() {
        return this.accelerated;
    }

    /// {@return whether turning the wheel quickly takes several items per step}
    public boolean isAccelerated() {
        return acceleratedProperty().get();
    }

    /// Sets whether turning the wheel quickly takes several items per step.
    ///
    /// @param accelerated `true` for a long list, which would take many turns otherwise
    public void setAccelerated(final boolean accelerated) {
        acceleratedProperty().set(accelerated);
    }

    /// {@return the property for the text of what the wheel selects, which a screen reader reads out}
    public StringProperty valueTextProperty() {
        return this.valueText;
    }

    /// {@return the text of what the wheel selects}
    public String getValueText() {
        return valueTextProperty().get();
    }

    /// Sets the text of what the wheel selects.
    ///
    /// @param valueText the text
    public void setValueText(final String valueText) {
        valueTextProperty().set(valueText);
    }

    /// Sets what happens when the wheel is turned.
    ///
    /// @param onTurned receives the number of steps, positive if turned clockwise
    public void setOnTurned(final IntConsumer onTurned) {
        this.onTurned = onTurned;
    }

    /// {@return the angle the wheel has been turned by in degrees, clockwise}
    double getAngle() {
        return this.marks.getRotate();
    }

    /// Starts to turn the wheel.
    ///
    /// @param id     the identifier of the pointer
    /// @param sceneX the horizontal position of the pointer
    /// @param sceneY the vertical position of the pointer
    private void startTurning(final int id, final double sceneX, final double sceneY) {
        if (this.pointer != NONE) {
            return;
        }

        this.pointer = id;
        this.direction = toDirection(sceneToLocal(sceneX, sceneY));
        this.rest = 0;
        this.speed = 0;
        this.lastTime = this.clock.getAsLong();
        requestFocus();
    }

    /// Turns the wheel along with the pointer.
    ///
    /// @param id     the identifier of the pointer
    /// @param sceneX the horizontal position of the pointer
    /// @param sceneY the vertical position of the pointer
    private void turn(final int id, final double sceneX, final double sceneY) {
        if (this.pointer != id) {
            return;
        }

        final var previous = this.direction;
        this.direction = toDirection(sceneToLocal(sceneX, sceneY));
        if (Double.isNaN(previous) || Double.isNaN(this.direction)) {
            return;
        }

        // The shorter way round, because the direction jumps by a full turn at the bottom
        final var turned = Math.IEEEremainder(this.direction - previous, 360);
        this.marks.setRotate(this.marks.getRotate() + turned);
        measureSpeed(Math.abs(turned));

        this.rest += turned;
        final var stepAngle = 360d / this.stepsPerTurn;
        final var steps = (int) (this.rest / stepAngle);
        this.rest -= steps * stepAngle;
        if (steps != 0) {
            this.onTurned.accept(steps * getFactor());
        }
    }

    /// Updates the speed. It is smoothed, because the pointer moves unevenly.
    ///
    /// @param turned the angle turned since the last time in degrees
    private void measureSpeed(final double turned) {
        final var now = this.clock.getAsLong();
        final var elapsed = Math.max(now - this.lastTime, 1_000_000);
        this.lastTime = now;

        final var weight = Math.exp(-elapsed / SPEED_MEMORY);
        this.speed = weight * this.speed + (1 - weight) * turned / elapsed * 1e9;
    }

    /// {@return the number of items to take per step at the current speed}
    private int getFactor() {
        if (!isAccelerated() || this.speed < FAST_SPEED) {
            return 1;
        }
        return this.speed < FASTEST_SPEED ? FAST_FACTOR : FASTEST_FACTOR;
    }

    /// Lets go of the wheel.
    ///
    /// @param id the identifier of the pointer
    private void stopTurning(final int id) {
        if (this.pointer == id) {
            this.pointer = NONE;
        }
    }

    /// Turns the wheel by whole steps, regardless of the speed.
    ///
    /// @param steps the number of steps, positive to turn it clockwise
    private void turnBySteps(final int steps) {
        if (steps != 0) {
            this.marks.setRotate(this.marks.getRotate() + steps * 360d / this.stepsPerTurn);
            this.onTurned.accept(steps);
        }
    }

    /// Returns the direction in which a point lies from the center.
    ///
    /// @param point the point in the coordinates of the wheel
    /// @return the angle in degrees clockwise from the top, not a number if the point is too close to the center
    private double toDirection(final Point2D point) {
        final var x = point.getX() - getWidth() / 2;
        final var y = point.getY() - getHeight() / 2;
        return Math.hypot(x, y) < this.radius * DEAD_ZONE ? Double.NaN : Math.toDegrees(Math.atan2(x, -y));
    }

    /// Handles a pressed mouse button.
    ///
    /// @param event the mouse event
    private void onMousePressed(final MouseEvent event) {
        // The mouse events derived from a touch are ignored, because the touch itself turns the wheel. That
        // way it can be turned while other fingers hold keys, for which no mouse events are derived.
        if (!event.isSynthesized() && event.getButton() == MouseButton.PRIMARY) {
            startTurning(MOUSE, event.getSceneX(), event.getSceneY());
        }
        event.consume();
    }

    /// Handles the mouse moving with a button pressed.
    ///
    /// @param event the mouse event
    private void onMouseDragged(final MouseEvent event) {
        if (!event.isSynthesized()) {
            turn(MOUSE, event.getSceneX(), event.getSceneY());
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

    /// Handles a finger touching the wheel.
    ///
    /// @param event the touch event
    private void onTouchPressed(final TouchEvent event) {
        final var point = event.getTouchPoint();
        startTurning(point.getId(), point.getSceneX(), point.getSceneY());
        event.consume();
    }

    /// Handles a finger moving after it touched the wheel.
    ///
    /// @param event the touch event
    private void onTouchMoved(final TouchEvent event) {
        final var point = event.getTouchPoint();
        turn(point.getId(), point.getSceneX(), point.getSceneY());
        event.consume();
    }

    /// Handles a finger leaving the wheel.
    ///
    /// @param event the touch event
    private void onTouchReleased(final TouchEvent event) {
        stopTurning(event.getTouchPoint().getId());
        event.consume();
    }

    /// Handles the mouse wheel, which turns the wheel by one step per notch.
    ///
    /// @param event the scroll event
    private void onScroll(final ScrollEvent event) {
        turnBySteps(this.notches.take(event, this));
        event.consume();
    }

    /// Handles a key.
    ///
    /// @param event the key event
    private void onKeyPressed(final KeyEvent event) {
        switch (event.getCode()) {
            case UP, KP_UP, RIGHT, KP_RIGHT -> turnBySteps(1);
            case DOWN, KP_DOWN, LEFT, KP_LEFT -> turnBySteps(-1);
            case PAGE_UP -> turnBySteps(this.pageSteps);
            case PAGE_DOWN -> turnBySteps(-this.pageSteps);
            default -> {
                return;
            }
        }
        event.consume();
    }

    @Override
    public Object queryAccessibleAttribute(final AccessibleAttribute attribute, final Object... parameters) {
        return switch (attribute) {
            case VALUE_STRING -> getValueText();
            case EDITABLE -> false;
            default -> super.queryAccessibleAttribute(attribute, parameters);
        };
    }

    @Override
    public void executeAccessibleAction(final AccessibleAction action, final Object... parameters) {
        switch (action) {
            case INCREMENT -> turnBySteps(1);
            case DECREMENT -> turnBySteps(-1);
            default -> super.executeAccessibleAction(action, parameters);
        }
    }

    @Override
    protected void layoutChildren() {
        final var x = getWidth() / 2 - this.radius;
        final var y = getHeight() / 2 - this.radius;
        final var size = 2 * this.radius;
        this.rim.resizeRelocate(x - RIM, y - RIM, size + 2 * RIM, size + 2 * RIM);
        this.disc.resizeRelocate(x, y, size, size);
        this.marks.resizeRelocate(x, y, size, size);
    }

    @Override
    protected double computePrefWidth(final double height) {
        return 2 * (this.radius + RIM);
    }

    @Override
    protected double computePrefHeight(final double width) {
        return 2 * (this.radius + RIM);
    }

    @Override
    protected double computeMinWidth(final double height) {
        return computePrefWidth(height);
    }

    @Override
    protected double computeMinHeight(final double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computeMaxWidth(final double height) {
        return computePrefWidth(height);
    }

    @Override
    protected double computeMaxHeight(final double width) {
        return computePrefHeight(width);
    }
}
