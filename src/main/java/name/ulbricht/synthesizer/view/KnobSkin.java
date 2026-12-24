package name.ulbricht.synthesizer.view;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;
import javafx.scene.shape.Line;
import javafx.scene.text.Text;

/// Draws a [Knob]: the dial with its pointer, surrounded by a scale of the major ticks.
final class KnobSkin extends SkinBase<Knob> {

    /// Angle in degrees between the middle of the range, which is at the top, and each of its ends.
    private static final double MAX_ANGLE = 135;

    private static final double DIAL_RADIUS = 34;
    private static final double POINTER_WIDTH = 4;
    private static final double POINTER_LENGTH = 15;

    /// Distance of the pointer from the edge of the dial.
    private static final double POINTER_MARGIN = 4;

    private static final double TICK_START = DIAL_RADIUS + 4;
    private static final double TICK_END = DIAL_RADIUS + 10;

    /// Distance of the center of a tick label from the center of the dial, across and down. A label is wider
    /// than high, so it needs more room at the sides.
    private static final double LABEL_RADIUS_X = DIAL_RADIUS + 25;
    private static final double LABEL_RADIUS_Y = DIAL_RADIUS + 18;

    private static final double WIDTH = 2 * (LABEL_RADIUS_X + 13);
    private static final double CENTER_Y = LABEL_RADIUS_Y + 8;
    private static final double HEIGHT = CENTER_Y + LABEL_RADIUS_Y * Math.sin(Math.toRadians(MAX_ANGLE - 90)) + 9;

    private final Region dial = new Region();
    private final Region pointer = new Region();
    private final List<Line> ticks = new ArrayList<>();
    private final List<Text> labels = new ArrayList<>();

    /// Creates the skin.
    ///
    /// @param knob the knob to draw
    KnobSkin(final Knob knob) {
        super(knob);

        this.dial.getStyleClass().add("dial");
        this.pointer.getStyleClass().add("pointer");

        createScale();

        registerChangeListener(knob.valueProperty(), _ -> knob.requestLayout());
        registerChangeListener(knob.minProperty(), _ -> createScale());
        registerChangeListener(knob.maxProperty(), _ -> createScale());
        registerChangeListener(knob.majorTickUnitProperty(), _ -> createScale());
        registerChangeListener(knob.labelFormatterProperty(), _ -> createScale());
    }

    /// Creates the ticks and their labels.
    private void createScale() {
        final var knob = getSkinnable();
        final var formatter = knob.getLabelFormatter();
        final var count = (int) Math.round((knob.getMax() - knob.getMin()) / knob.getMajorTickUnit());

        this.ticks.clear();
        this.labels.clear();

        for (var index = 0; index <= count; index++) {
            final var value = knob.getMin() + index * knob.getMajorTickUnit();

            final var tick = new Line();
            tick.getStyleClass().add("tick");
            this.ticks.add(tick);

            final var label = new Text(formatter != null ? formatter.toString(value) : "%.0f".formatted(value));
            label.getStyleClass().add("tick-label");
            this.labels.add(label);
        }

        getChildren().setAll(this.ticks);
        getChildren().addAll(this.labels);
        getChildren().addAll(this.dial, this.pointer);
        knob.requestLayout();
    }

    /// Returns the angle of a value, clockwise from the top.
    ///
    /// @param value the value
    /// @return the angle in degrees
    private double toAngle(final double value) {
        final var knob = getSkinnable();
        final var range = knob.getMax() - knob.getMin();
        return range > 0 ? ((value - knob.getMin()) / range * 2 - 1) * MAX_ANGLE : 0;
    }

    @Override
    protected void layoutChildren(final double contentX, final double contentY, final double contentWidth,
            final double contentHeight) {
        final var knob = getSkinnable();
        final var centerX = Math.round(contentX + contentWidth / 2);
        final var centerY = Math.round(contentY + (contentHeight - HEIGHT) / 2 + CENTER_Y);

        for (var index = 0; index < this.ticks.size(); index++) {
            final var angle = Math.toRadians(toAngle(knob.getMin() + index * knob.getMajorTickUnit()));
            final var x = Math.sin(angle);
            final var y = -Math.cos(angle);

            final var tick = this.ticks.get(index);
            tick.setStartX(centerX + x * TICK_START);
            tick.setStartY(centerY + y * TICK_START);
            tick.setEndX(centerX + x * TICK_END);
            tick.setEndY(centerY + y * TICK_END);

            final var label = this.labels.get(index);
            final var bounds = label.getLayoutBounds();
            label.relocate(Math.round(centerX + x * LABEL_RADIUS_X - bounds.getWidth() / 2),
                    Math.round(centerY + y * LABEL_RADIUS_Y - bounds.getHeight() / 2));
        }

        this.dial.resizeRelocate(centerX - DIAL_RADIUS, centerY - DIAL_RADIUS, 2 * DIAL_RADIUS, 2 * DIAL_RADIUS);

        // A node turns around its own center, so the pointer is moved to where its center belongs
        final var angle = toAngle(knob.getValue());
        final var distance = DIAL_RADIUS - POINTER_MARGIN - POINTER_LENGTH / 2;
        this.pointer.resizeRelocate(
                centerX + Math.sin(Math.toRadians(angle)) * distance - POINTER_WIDTH / 2,
                centerY - Math.cos(Math.toRadians(angle)) * distance - POINTER_LENGTH / 2,
                POINTER_WIDTH, POINTER_LENGTH);
        this.pointer.setRotate(angle);
    }

    @Override
    protected double computePrefWidth(final double height, final double topInset, final double rightInset,
            final double bottomInset, final double leftInset) {
        return leftInset + WIDTH + rightInset;
    }

    @Override
    protected double computePrefHeight(final double width, final double topInset, final double rightInset,
            final double bottomInset, final double leftInset) {
        return topInset + HEIGHT + bottomInset;
    }

    @Override
    protected double computeMinWidth(final double height, final double topInset, final double rightInset,
            final double bottomInset, final double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMinHeight(final double width, final double topInset, final double rightInset,
            final double bottomInset, final double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }
}
