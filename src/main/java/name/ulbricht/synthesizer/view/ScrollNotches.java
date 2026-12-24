package name.ulbricht.synthesizer.view;

import javafx.scene.Node;
import javafx.scene.input.ScrollEvent;

/// Counts the notches a control is turned by with the mouse wheel.
final class ScrollNotches {

    /// Distance the mouse wheel reports for one notch, unless the system is set to another one.
    private static final double NOTCH = 40;

    /// Tolerance for the rounding errors of the distance, in notches.
    private static final double TOLERANCE = 1e-6;

    /// Whether the scroll distances are independent of the scale of the display.
    private static final boolean UNSCALED = System.getProperty("os.name", "").startsWith("Mac");

    /// The part of a notch that has been scrolled without completing it.
    private double rest;

    /// Adds the distance of a scroll event and takes the notches completed by it.
    ///
    /// A touch pad reports many small distances instead of whole notches, so the rest is kept.
    ///
    /// @param event the scroll event
    /// @param node  the node that received the event
    /// @return the number of whole notches, negative if the mouse wheel is turned down
    int take(final ScrollEvent event, final Node node) {
        // A finger on the screen scrolls as well, but it already turns the control
        if (event.isDirect() || event.isInertia()) {
            return 0;
        }

        final var window = node.getScene().getWindow();
        this.rest += toNotches(event, UNSCALED || window == null ? 1 : window.getOutputScaleY());
        final var notches = (int) (this.rest + Math.copySign(TOLERANCE, this.rest));
        this.rest -= notches;
        return notches;
    }

    /// Converts the distance of a scroll event into notches of the mouse wheel.
    ///
    /// JavaFX divides the distance by the scale of the display and multiplies it by the number of lines the
    /// system is set to scroll per notch. Neither may change how far a notch turns the control.
    ///
    /// @param event the scroll event
    /// @param scale the scale the distance has been divided by
    /// @return the number of notches, negative if the mouse wheel is turned down
    static double toNotches(final ScrollEvent event, final double scale) {
        final var byLines = event.getTextDeltaYUnits() == ScrollEvent.VerticalTextScrollUnits.LINES
                && event.getMultiplierY() > 0;
        return event.getDeltaY() * scale / (byLines ? event.getMultiplierY() : NOTCH);
    }
}
