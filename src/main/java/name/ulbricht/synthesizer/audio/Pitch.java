package name.ulbricht.synthesizer.audio;

import name.ulbricht.synthesizer.Messages;

/// Converts between MIDI note numbers, frequencies and note names.
///
/// A MIDI note number identifies one key of the keyboard. 21 is the lowest key A0 of a piano, 108 the
/// highest key C8 and 69 is A4, the key the concert pitch refers to.
public final class Pitch {

    /// MIDI note number of the lowest key of a piano, A0.
    public static final int LOWEST_NOTE = 21;

    /// MIDI note number of the highest key of a piano, C8.
    public static final int HIGHEST_NOTE = 108;

    /// MIDI note number of A4, the key the concert pitch refers to.
    private static final int REFERENCE_NOTE = 69;

    /// Number of semitones an octave is divided into.
    private static final int SEMITONES_PER_OCTAVE = 12;

    /// Prevents instantiation of this utility class.
    private Pitch() {
        // Nothing to do
    }

    /// Returns the frequency of a note.
    ///
    /// Twelve semitones double the frequency, and every semitone covers the same ratio, so the
    /// distance in semitones enters as an exponent rather than as a summand.
    ///
    /// @param midiNote           the MIDI note number
    /// @param referenceFrequency the frequency of A4 in Hertz
    /// @return the frequency in Hertz
    public static double toFrequency(final int midiNote, final double referenceFrequency) {
        return referenceFrequency * Math.pow(2, (double) (midiNote - REFERENCE_NOTE) / SEMITONES_PER_OCTAVE);
    }

    /// Returns whether a note is played on a black key.
    ///
    /// @param midiNote the MIDI note number
    /// @return `true` for a black key, `false` for a white one
    public static boolean isSharp(final int midiNote) {
        return switch (Math.floorMod(midiNote, SEMITONES_PER_OCTAVE)) {
            case 1, 3, 6, 8, 10 -> true;
            default -> false;
        };
    }

    /// Returns the localized name of a note, for example `C4`.
    ///
    /// The names of the twelve semitones come from the resource bundle, because they are not the same
    /// in every language. German names the semitone 10 `B` and the semitone 11 `H`, where English
    /// names them `A#` and `B`, so a hard coded name would be wrong in one of the two languages.
    ///
    /// @param midiNote the MIDI note number
    /// @return the name of the note followed by the number of its octave
    public static String getName(final int midiNote) {
        final var semitone = Math.floorMod(midiNote, SEMITONES_PER_OCTAVE);
        final var octave = Math.floorDiv(midiNote, SEMITONES_PER_OCTAVE) - 1;

        return Messages.getString("note." + semitone) + octave;
    }
}
