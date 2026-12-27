package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.TouchEvent;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/// Tests which notes the mouse and the fingers play, and the layout of the keys. The events are sent to a
/// keyboard that belongs to no scene, so no display is needed.
class KeyboardViewTest {

    /// Width of a white key in the tests.
    private static final double KEY_WIDTH = 20;

    /// A vertical position below the black keys.
    private static final double WHITE_Y = 150;

    /// A vertical position on the black keys.
    private static final double BLACK_Y = 20;

    /// A position on each of the two lowest white keys, A0 and B0, and between them on A#0.
    private static final double A0 = KEY_WIDTH / 2;
    private static final double B0 = KEY_WIDTH * 1.5;
    private static final double A_SHARP_0 = KEY_WIDTH;

    /// A position outside the keyboard.
    private static final double OUTSIDE = -50;

    private KeyboardView keyboard;
    private final List<String> events = new ArrayList<>();

    @BeforeEach
    void createKeyboard() throws Exception {
        this.keyboard = HeadlessToolkit.call(KeyboardView::new);
        layOut(52 * KEY_WIDTH);
        this.keyboard.setOnNoteOn(note -> this.events.add("on " + note));
        this.keyboard.setOnNoteOff(note -> this.events.add("off " + note));
    }

    @Test
    void clickPlaysTheKeyUntilTheButtonIsReleased() {
        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        assertEquals(List.of(21), activeNotes());
        mouse(MouseEvent.MOUSE_RELEASED, A0, WHITE_Y);

        assertEquals(List.of("on 21", "off 21"), this.events);
        assertEquals(List.of(), activeNotes());
    }

    @Test
    void blackKeyLiesAboveTheWhiteOnes() {
        mouse(MouseEvent.MOUSE_PRESSED, A_SHARP_0, BLACK_Y);

        assertEquals(List.of("on 22"), this.events);
    }

    @Test
    void shadowOfABlackKeyBelongsToTheWhiteOne() {
        keys().stream().filter(KeyView::isSharp).forEach(key -> key.setEffect(new DropShadow(20, Color.BLACK)));

        // The black key is 12 pixels wide
        mouse(MouseEvent.MOUSE_PRESSED, A_SHARP_0 - 8, BLACK_Y);

        assertEquals(List.of("on 21"), this.events);
    }

    @Test
    void dragFollowsThePointer() {
        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        mouse(MouseEvent.MOUSE_DRAGGED, A0 + 1, WHITE_Y);
        mouse(MouseEvent.MOUSE_DRAGGED, B0, WHITE_Y);
        mouse(MouseEvent.MOUSE_DRAGGED, OUTSIDE, WHITE_Y);

        assertEquals(List.of("on 21", "off 21", "on 23", "off 23"), this.events);
    }

    @Test
    void secondMouseButtonDoesNotEndTheNote() {
        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        // The primary button is held all the time
        mouseWhilePrimaryDown(MouseEvent.MOUSE_PRESSED, true);
        mouseWhilePrimaryDown(MouseEvent.MOUSE_RELEASED, false);
        assertEquals(List.of("on 21"), this.events);

        mouse(MouseEvent.MOUSE_RELEASED, A0, WHITE_Y);
        assertEquals(List.of("on 21", "off 21"), this.events);
    }

    @Test
    void everyFingerHoldsItsOwnNote() {
        touch(TouchEvent.TOUCH_PRESSED, 1, A0);
        touch(TouchEvent.TOUCH_PRESSED, 2, B0);
        assertEquals(List.of(21, 23), activeNotes());
        touch(TouchEvent.TOUCH_RELEASED, 1, A0);

        assertEquals(List.of("on 21", "on 23", "off 21"), this.events);
        assertEquals(List.of(23), activeNotes());
    }

    @Test
    void keySoundsUntilTheLastFingerLeavesIt() {
        touch(TouchEvent.TOUCH_PRESSED, 1, A0);
        touch(TouchEvent.TOUCH_PRESSED, 2, B0);
        touch(TouchEvent.TOUCH_MOVED, 2, A0);
        touch(TouchEvent.TOUCH_MOVED, 2, B0);
        assertEquals(List.of("on 21", "on 23", "off 23", "on 23"), this.events);
        assertEquals(List.of(21, 23), activeNotes());

        touch(TouchEvent.TOUCH_MOVED, 2, A0);
        touch(TouchEvent.TOUCH_RELEASED, 1, A0);
        assertEquals(List.of(21), activeNotes());
        touch(TouchEvent.TOUCH_RELEASED, 2, A0);
        assertEquals(List.of("on 21", "on 23", "off 23", "on 23", "off 23", "off 21"), this.events);
    }

    @Test
    void mouseDoesNotEndTheNoteOfAFinger() {
        touch(TouchEvent.TOUCH_PRESSED, 1, A0);
        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        mouse(MouseEvent.MOUSE_RELEASED, A0, WHITE_Y);

        assertEquals(List.of("on 21"), this.events);
    }

    @Test
    void mouseEventsDerivedFromATouchAreIgnored() {
        mouseFromTouch(MouseEvent.MOUSE_PRESSED, A0);
        assertEquals(List.of(), this.events);

        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        mouseFromTouch(MouseEvent.MOUSE_DRAGGED, B0);
        mouseFromTouch(MouseEvent.MOUSE_RELEASED, B0);
        assertEquals(List.of("on 21"), this.events);
    }

    @Test
    void releaseAllNotesEndsEveryNoteOnce() {
        mouse(MouseEvent.MOUSE_PRESSED, A0, WHITE_Y);
        touch(TouchEvent.TOUCH_PRESSED, 1, A0);
        touch(TouchEvent.TOUCH_PRESSED, 2, B0);
        this.events.clear();

        this.keyboard.releaseAllNotes();
        assertEquals(List.of("off 21", "off 23"), this.events.stream().sorted().toList());
        assertEquals(List.of(), activeNotes());
    }

    @Test
    void whiteKeysLeaveNoGap() {
        // Not a multiple of the 52 white keys, so the borders have to be rounded
        layOut(1003);

        var right = 0d;
        for (final var key : keys()) {
            if (!key.isSharp()) {
                assertEquals(right, key.getLayoutX(), "note " + key.getNote());
                right = key.getLayoutX() + key.getWidth();
            }
        }
        assertEquals(1003, right);
    }

    @Test
    void namesAppearOnlyWhereTheyFit() {
        layOut(52 * 17);
        assertEquals(List.of(), namedNotes());

        layOut(52 * 18);
        assertEquals(52, namedNotes().size());

        // A black key is 60 percent as wide as a white one: 11.4 pixels are too narrow for its longer name
        layOut(52 * 19);
        assertEquals(52, namedNotes().size());

        // The smallest width of the window
        layOut(1060);
        assertEquals(88, namedNotes().size());

        this.keyboard.setShowLabels(false);
        this.keyboard.layout();
        assertEquals(List.of(), namedNotes());
    }

    @Test
    void namesOfBlackKeysShrinkWithTheKeys() {
        assertEquals(7, KeyboardView.toBlackNameSize(12.2));
        assertEquals(8, KeyboardView.toBlackNameSize(14.8));
        assertEquals(9, KeyboardView.toBlackNameSize(16));
        assertEquals(9, KeyboardView.toBlackNameSize(30));
    }

    private void layOut(final double width) {
        this.keyboard.resize(width, 180);
        this.keyboard.layout();
    }

    private void mouse(final EventType<MouseEvent> type, final double x, final double y) {
        PointerEvents.mouse(this.keyboard, type, x, y, false);
    }

    /// Sends a mouse event the system has derived from a touch of a white key.
    private void mouseFromTouch(final EventType<MouseEvent> type, final double x) {
        PointerEvents.mouse(this.keyboard, type, x, WHITE_Y, true);
    }

    /// Sends a mouse event at the lowest key while the primary button is held.
    private void mouseWhilePrimaryDown(final EventType<MouseEvent> type, final boolean secondaryDown) {
        Event.fireEvent(this.keyboard, new MouseEvent(type, A0, WHITE_Y, A0, WHITE_Y, MouseButton.PRIMARY, 1, false,
                false, false, false, true, false, secondaryDown, false, false, true,
                new PickResult(this.keyboard, A0, WHITE_Y)));
    }

    private void touch(final EventType<TouchEvent> type, final int id, final double x) {
        PointerEvents.touch(this.keyboard, type, id, x, WHITE_Y);
    }

    private List<KeyView> keys() {
        final var keys = this.keyboard.getChildrenUnmodifiable().stream().map(KeyView.class::cast).toList();
        assertFalse(keys.isEmpty());
        return keys;
    }

    private List<Integer> activeNotes() {
        final var active = PseudoClass.getPseudoClass("active");
        return keys().stream().filter(key -> key.getPseudoClassStates().contains(active)).map(KeyView::getNote)
                .toList();
    }

    private List<Integer> namedNotes() {
        return keys().stream().filter(key -> !key.getText().isEmpty()).map(KeyView::getNote).toList();
    }
}
