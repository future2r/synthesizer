package name.ulbricht.synthesizer.view;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import name.ulbricht.synthesizer.audio.Pitch;

/// One key of the keyboard.
///
/// Derived from [Label] rather than from a plain region, because the key carries the name of its note
/// and a label already brings the text rendering along with it.
public final class KeyView extends Label {

    /// Pseudo class set while the key is played.
    ///
    /// A pseudo class of its own rather than the built-in `pressed` state, which follows a single
    /// pointer and does not describe a key that is held by one of several fingers.
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");

    private final int note;
    private final boolean sharp;
    private final String name;

    /// Creates a key.
    ///
    /// @param note the MIDI note number of the key
    public KeyView(final int note) {
        this.note = note;
        this.sharp = Pitch.isSharp(note);
        this.name = Pitch.getName(note);

        getStyleClass().addAll("key", this.sharp ? "black" : "white");

        setAlignment(Pos.BOTTOM_CENTER);

        // Without this a name that does not fit would be replaced by an ellipsis, which says even less
        // than the truncated name
        setTextOverrun(OverrunStyle.CLIP);
    }

    /// {@return the MIDI note number of the key}
    public int getNote() {
        return this.note;
    }

    /// {@return whether this is a black key}
    public boolean isSharp() {
        return this.sharp;
    }

    /// Marks the key as played or released.
    ///
    /// @param active `true` while the key is played
    public void setActive(final boolean active) {
        pseudoClassStateChanged(ACTIVE, active);
    }

    /// Shows or hides the name of the note.
    ///
    /// @param visible `true` to show the name
    public void setNameVisible(final boolean visible) {
        setText(visible ? this.name : "");
    }
}
