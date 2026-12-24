package name.ulbricht.synthesizer.view;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;
import javafx.scene.shape.Line;
import javafx.scene.text.Text;

/// Draws a [Knob]: the dial with its pointer, surrounded by a scale of the major ticks.
///
/// If the ticks have names, each one is printed on the outer side of the label, or above it at the top.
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

    /// Distance of a label with a name from the end of its tick.
    private static final double NAMED_LABEL_GAP = 6;

    /// Distance of the center of the dial from the lower edge, the same as in an [EndlessWheel] of the default
    /// size, so that both can be aligned.
    private static final double CENTER_ABOVE_BOTTOM = 48;

    /// Horizontal distance from the center from which on a tick lies at the side rather than at the top.
    private static final double SIDE = 1;


    private final Region dial = new Region();
    private final Region pointer = new Region();
    private final List<Line> ticks = new ArrayList<>();
    private final List<Text> labels = new ArrayList<>();

    /// Whether the labels carry names.
    private boolean named;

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
        registerChangeListener(knob.nameFormatterProperty(), _ -> createScale());
    }

    /// Creates the ticks and their labels.
    private void createScale() {
        final var knob = getSkinnable();
        final var count = (int) Math.round((knob.getMax() - knob.getMin()) / knob.getMajorTickUnit());

        this.named = knob.getNameFormatter() != null;
        this.ticks.clear();
        this.labels.clear();

        for (var index = 0; index <= count; index++) {
            final var value = knob.getMin() + index * knob.getMajorTickUnit();

            final var tick = new Line();
            tick.getStyleClass().add("tick");
            this.ticks.add(tick);

            final var label = new Text(createLabel(value));
            label.getStyleClass().add("tick-label");
            this.labels.add(label);
        }

        getChildren().setAll(this.ticks);
        getChildren().addAll(this.labels);
        getChildren().addAll(this.dial, this.pointer);
        knob.requestLayout();
    }

    /// Creates the text printed at a tick.
    ///
    /// @param value the value of the tick
    /// @return the label, together with its name if there is one
    private String createLabel(final double value) {
        final var knob = getSkinnable();
        final var formatter = knob.getLabelFormatter();
        final var label = formatter != null ? formatter.toString(value) : "%.0f".formatted(value);
        if (!this.named) {
            return label;
        }

        final var name = knob.getNameFormatter().toString(value);
        final var side = Math.sin(Math.toRadians(toAngle(value))) * TICK_END;
        if (Math.abs(side) < SIDE) {
            return name + "\n" + label;
        }
        return side < 0 ? name + "  " + label : label + "  " + name;
    }

    /// Returns the horizontal position of a label, relative to the center of the dial.
    ///
    /// @param index the index of the tick
    /// @return the position of the left edge
    private double getLabelX(final int index) {
        final var x = Math.sin(getTickAngle(index));
        final var width = this.labels.get(index).getLayoutBounds().getWidth();
        if (!this.named) {
            return x * LABEL_RADIUS_X - width / 2;
        }
        if (Math.abs(x * TICK_END) < SIDE) {
            return -width / 2;
        }
        return x < 0 ? x * TICK_END - NAMED_LABEL_GAP - width : x * TICK_END + NAMED_LABEL_GAP;
    }

    /// Returns the vertical position of a label, relative to the center of the dial.
    ///
    /// @param index the index of the tick
    /// @return the position of the upper edge
    private double getLabelY(final int index) {
        final var angle = getTickAngle(index);
        final var y = -Math.cos(angle);
        final var height = this.labels.get(index).getLayoutBounds().getHeight();
        if (this.named && Math.abs(Math.sin(angle) * TICK_END) < SIDE) {
            // Two lines stand on the tick instead of being centered above it
            return y * TICK_END - height;
        }
        return y * LABEL_RADIUS_Y - height / 2;
    }

    /// Returns the angle of a tick.
    ///
    /// @param index the index of the tick
    /// @return the angle in radians, clockwise from the top
    private double getTickAngle(final int index) {
        final var knob = getSkinnable();
        return Math.toRadians(toAngle(knob.getMin() + index * knob.getMajorTickUnit()));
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
        final var centerY = Math.round(contentY + contentHeight - CENTER_ABOVE_BOTTOM);

        for (var index = 0; index < this.ticks.size(); index++) {
            final var angle = getTickAngle(index);
            final var x = Math.sin(angle);
            final var y = -Math.cos(angle);

            final var tick = this.ticks.get(index);
            tick.setStartX(centerX + x * TICK_START);
            tick.setStartY(centerY + y * TICK_START);
            tick.setEndX(centerX + x * TICK_END);
            tick.setEndY(centerY + y * TICK_END);

            final var label = this.labels.get(index);
            label.relocate(Math.round(centerX + getLabelX(index)), Math.round(centerY + getLabelY(index)));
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
        var extent = DIAL_RADIUS;
        for (var index = 0; index < this.labels.size(); index++) {
            final var x = getLabelX(index);
            extent = Math.max(extent, Math.max(-x, x + this.labels.get(index).getLayoutBounds().getWidth()));
        }
        return leftInset + 2 * Math.ceil(extent) + rightInset;
    }

    @Override
    protected double computePrefHeight(final double width, final double topInset, final double rightInset,
            final double bottomInset, final double leftInset) {
        var extent = DIAL_RADIUS;
        for (var index = 0; index < this.labels.size(); index++) {
            extent = Math.max(extent, -getLabelY(index));
        }
        return topInset + Math.ceil(extent) + CENTER_ABOVE_BOTTOM + bottomInset;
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
