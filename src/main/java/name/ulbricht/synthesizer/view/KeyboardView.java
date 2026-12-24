package name.ulbricht.synthesizer.view;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntConsumer;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Region;
import name.ulbricht.synthesizer.audio.Pitch;

/// The keyboard of a piano with all its 88 keys, played with the mouse or with several fingers.
///
/// The class is instantiated by the FXML loader and therefore keeps a constructor without arguments.
/// It knows nothing about the synthesizer: which note is played is reported to the handlers the
/// controller installs.
public final class KeyboardView extends Region {

    /// Number of white keys between the lowest and the highest key of a piano.
    private static final int WHITE_KEY_COUNT = 52;

    /// Width of a black key relative to the width of a white one.
    private static final double BLACK_KEY_WIDTH_RATIO = 0.6;

    /// Height of a black key relative to the height of the keyboard.
    private static final double BLACK_KEY_HEIGHT_RATIO = 0.62;

    /// Smallest width in pixels a white key is given.
    private static final double MIN_KEY_WIDTH = 16;

    /// Smallest width in pixels a white key needs before its name fits on it.
    private static final double MIN_WHITE_NAME_WIDTH = 18;

    /// Smallest width in pixels a black key needs before its name fits on it, written in two lines. In the
    /// smallest window the black keys are just wide enough.
    private static final double MIN_BLACK_NAME_WIDTH = 12;

    /// Font size in pixels of the names on the black keys if there is room for it, the one of the white keys.
    private static final double MAX_BLACK_NAME_SIZE = 9;

    /// Height of the keyboard in pixels if nothing else is given.
    private static final double DEFAULT_HEIGHT = 180;

    /// All keys ordered by their note, the lowest one first.
    private final KeyView[] keys = new KeyView[Pitch.HIGHEST_NOTE - Pitch.LOWEST_NOTE + 1];

    /// The key each finger currently rests on, addressed by the identifier of its touch point.
    private final Map<Integer, KeyView> touchedKeys = new HashMap<>();

    /// The key the mouse currently rests on while a button is pressed.
    private KeyView mouseKey;

    private final BooleanProperty showLabels = new SimpleBooleanProperty(this, "showLabels", true);

    private IntConsumer onNoteOn = _ -> {
    };
    private IntConsumer onNoteOff = _ -> {
    };

    /// Creates a keyboard with all its keys.
    public KeyboardView() {
        getStyleClass().add("keyboard");

        final var whiteKeys = new ArrayList<KeyView>();
        final var blackKeys = new ArrayList<KeyView>();

        for (var note = Pitch.LOWEST_NOTE; note <= Pitch.HIGHEST_NOTE; note++) {
            final var key = new KeyView(note);
            this.keys[note - Pitch.LOWEST_NOTE] = key;
            (key.isSharp() ? blackKeys : whiteKeys).add(key);
        }

        // The black keys overlap the white ones, so they are added last and end up on top
        getChildren().addAll(whiteKeys);
        getChildren().addAll(blackKeys);

        setMinWidth(WHITE_KEY_COUNT * MIN_KEY_WIDTH);
        setPrefHeight(DEFAULT_HEIGHT);

        // A name that appears or disappears changes nothing but the text of the keys, which the
        // layout assigns anyway
        this.showLabels.addListener(_ -> requestLayout());

        addEventHandler(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);

        addEventHandler(TouchEvent.TOUCH_PRESSED, this::onTouchPressed);
        addEventHandler(TouchEvent.TOUCH_MOVED, this::onTouchMoved);
        addEventHandler(TouchEvent.TOUCH_RELEASED, this::onTouchReleased);
    }

    /// {@return the property telling whether the keys carry the name of their note}
    public BooleanProperty showLabelsProperty() {
        return this.showLabels;
    }

    /// {@return whether the keys carry the name of their note}
    public boolean isShowLabels() {
        return showLabelsProperty().get();
    }

    /// Sets whether the keys carry the name of their note.
    ///
    /// @param showLabels `true` to show the names
    public void setShowLabels(final boolean showLabels) {
        showLabelsProperty().set(showLabels);
    }

    /// Sets the handler called when a note starts.
    ///
    /// @param onNoteOn the handler receiving the MIDI note number
    public void setOnNoteOn(final IntConsumer onNoteOn) {
        this.onNoteOn = Objects.requireNonNull(onNoteOn);
    }

    /// Sets the handler called when a note is released.
    ///
    /// @param onNoteOff the handler receiving the MIDI note number
    public void setOnNoteOff(final IntConsumer onNoteOff) {
        this.onNoteOff = Objects.requireNonNull(onNoteOff);
    }

    /// Releases every key that is currently played.
    ///
    /// Called before the application closes, so that no note keeps sounding.
    public void releaseAllNotes() {
        setMouseKey(null);
        List.copyOf(this.touchedKeys.keySet()).forEach(id -> setTouchKey(id, null));
    }

    /// Lays the keys out across the full width of the keyboard.
    ///
    /// The white keys share the width evenly, the black ones sit on the border between the two white
    /// keys they belong between. The borders are rounded before the width is derived from them rather
    /// than the other way round, because rounding a position and a width on their own leaves gaps
    /// between the keys.
    @Override
    protected void layoutChildren() {
        final var width = getWidth();
        final var height = getHeight();

        // The first layout pass may run before the keyboard has a size
        if (width <= 0 || height <= 0) {
            return;
        }

        final var whiteWidth = width / WHITE_KEY_COUNT;
        final var blackWidth = whiteWidth * BLACK_KEY_WIDTH_RATIO;
        final var blackHeight = Math.round(height * BLACK_KEY_HEIGHT_RATIO);

        final var showWhiteNames = isShowLabels() && whiteWidth >= MIN_WHITE_NAME_WIDTH;
        final var showBlackNames = isShowLabels() && blackWidth >= MIN_BLACK_NAME_WIDTH;

        // The same size for all black keys, although rounding makes some of them a pixel wider
        final var blackNameSize = toBlackNameSize(blackWidth);

        var whiteIndex = 0;

        for (final var key : this.keys) {
            final var border = Math.round(whiteIndex * whiteWidth);

            if (key.isSharp()) {
                final var left = Math.round(border - blackWidth / 2);
                final var right = Math.round(border + blackWidth / 2);

                key.setNameVisible(showBlackNames);
                key.setNameSize(blackNameSize);
                key.resizeRelocate(left, 0, right - left, blackHeight);
            } else {
                final var right = Math.round((whiteIndex + 1) * whiteWidth);

                key.setNameVisible(showWhiteNames);
                key.resizeRelocate(border, 0, right - border, height);

                whiteIndex++;
            }
        }
    }

    /// Returns the font size at which the longest name of a note fits on a black key.
    ///
    /// @param keyWidth the width of the key
    /// @return the font size in pixels, 7 on the narrowest key that carries a name
    static double toBlackNameSize(final double keyWidth) {
        return Math.min(Math.floor(keyWidth) / 2 + 1, MAX_BLACK_NAME_SIZE);
    }

    /// Handles a pressed mouse button.
    ///
    /// @param event the mouse event
    private void onMousePressed(final MouseEvent event) {
        // A device that reports touches also sends mouse events derived from them, even if the touches are
        // consumed. Ignoring the derived ones keeps a touch from playing its note twice.
        if (event.isSynthesized()) {
            return;
        }

        setMouseKey(findKeyAt(event.getSceneX(), event.getSceneY()));
        event.consume();
    }

    /// Handles the mouse moving with a button pressed, which slides from one key to the next.
    ///
    /// @param event the mouse event
    private void onMouseDragged(final MouseEvent event) {
        if (event.isSynthesized()) {
            return;
        }

        setMouseKey(findKeyAt(event.getSceneX(), event.getSceneY()));
        event.consume();
    }

    /// Handles a released mouse button.
    ///
    /// @param event the mouse event
    private void onMouseReleased(final MouseEvent event) {
        if (event.isSynthesized()) {
            return;
        }

        // The note lasts as long as any button is held
        if (!event.isPrimaryButtonDown() && !event.isMiddleButtonDown() && !event.isSecondaryButtonDown()) {
            setMouseKey(null);
        }
        event.consume();
    }

    /// Handles a finger touching the keyboard.
    ///
    /// @param event the touch event
    private void onTouchPressed(final TouchEvent event) {
        applyTouchPoint(event.getTouchPoint());
        event.consume();
    }

    /// Handles a finger sliding across the keyboard.
    ///
    /// @param event the touch event
    private void onTouchMoved(final TouchEvent event) {
        applyTouchPoint(event.getTouchPoint());
        event.consume();
    }

    /// Handles a finger leaving the keyboard.
    ///
    /// @param event the touch event
    private void onTouchReleased(final TouchEvent event) {
        setTouchKey(event.getTouchPoint().getId(), null);
        event.consume();
    }

    /// Plays the key a touch point rests on.
    ///
    /// @param touchPoint the touch point
    private void applyTouchPoint(final TouchPoint touchPoint) {
        setTouchKey(touchPoint.getId(), findKeyAt(touchPoint.getSceneX(), touchPoint.getSceneY()));
    }

    /// Moves the mouse from the key it played to another one.
    ///
    /// @param key the key the mouse rests on, or `null` if it rests on none
    private void setMouseKey(final KeyView key) {
        final var previous = this.mouseKey;
        if (previous == key) {
            return;
        }

        this.mouseKey = null;
        releaseKey(previous);

        pressKey(key);
        this.mouseKey = key;
    }

    /// Moves one finger from the key it played to another one.
    ///
    /// @param id  the identifier of the touch point
    /// @param key the key the finger rests on, or `null` if it rests on none
    private void setTouchKey(final int id, final KeyView key) {
        final var previous = this.touchedKeys.get(id);
        if (previous == key) {
            return;
        }

        this.touchedKeys.remove(id);
        releaseKey(previous);

        pressKey(key);
        if (key != null) {
            this.touchedKeys.put(id, key);
        }
    }

    /// Returns whether the mouse or a finger rests on a key.
    ///
    /// @param key the key
    /// @return `true` if the key is held
    private boolean isHeld(final KeyView key) {
        return this.mouseKey == key || this.touchedKeys.containsValue(key);
    }

    /// Starts the note of a key, unless the key is held already.
    ///
    /// @param key the key, or `null` for none
    private void pressKey(final KeyView key) {
        if (key == null || isHeld(key)) {
            return;
        }

        key.setActive(true);
        this.onNoteOn.accept(key.getNote());
    }

    /// Releases the note of a key, unless the key is still held.
    ///
    /// @param key the key, or `null` for none
    private void releaseKey(final KeyView key) {
        if (key == null || isHeld(key)) {
            return;
        }

        key.setActive(false);
        this.onNoteOff.accept(key.getNote());
    }

    /// Returns the key at a position on the screen.
    ///
    /// The keys are searched from the last one to the first, so that a black key is found before the
    /// white key it lies on. Asking the event for the node it hit would report the text node inside
    /// the key rather than the key itself, and would leave it open which node a drag refers to.
    ///
    /// @param sceneX the horizontal position in the coordinates of the scene
    /// @param sceneY the vertical position in the coordinates of the scene
    /// @return the key at that position, or `null` if there is none
    private KeyView findKeyAt(final double sceneX, final double sceneY) {
        final var position = sceneToLocal(sceneX, sceneY);

        for (final var child : getChildren().reversed()) {
            final var key = (KeyView) child;
            // The bounds in the parent would include the shadow of a black key
            if (key.getLayoutBounds().contains(key.parentToLocal(position))) {
                return key;
            }
        }

        return null;
    }
}
