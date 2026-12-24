package name.ulbricht.synthesizer.audio;

import java.util.Collection;
import java.util.Optional;

import name.ulbricht.synthesizer.Messages;

/// A chord with the note it is built on and the lowest note played.
///
/// @param quality the kind of the chord
/// @param root    the note the chord is built on, as the number of semitones above C from 0 to 11
/// @param bass    the lowest note, in the same way; another one than the root in an inversion
public record Chord(Quality quality, int root, int bass) {

    private static final int SEMITONES_PER_OCTAVE = 12;

    /// The kinds of chords, each given by the distances of its notes to the root in semitones.
    ///
    /// Two of them can consist of the same notes, such as a fourth on G and a second on C. Then the lowest note
    /// decides, which is why there is no sixth chord: it is a minor seventh chord in an inversion.
    public enum Quality {

        /// The major triad.
        MAJOR("chord.major", 0, 4, 7),
        /// The minor triad.
        MINOR("chord.minor", 0, 3, 7),
        /// The diminished triad.
        DIMINISHED("chord.diminished", 0, 3, 6),
        /// The augmented triad.
        AUGMENTED("chord.augmented", 0, 4, 8),
        /// The fourth in place of the third.
        SUSPENDED_FOURTH("chord.suspendedFourth", 0, 5, 7),
        /// The second in place of the third.
        SUSPENDED_SECOND("chord.suspendedSecond", 0, 2, 7),
        /// The major triad with a minor seventh.
        SEVENTH("chord.seventh", 0, 4, 7, 10),
        /// The major triad with a major seventh.
        MAJOR_SEVENTH("chord.majorSeventh", 0, 4, 7, 11),
        /// The minor triad with a minor seventh.
        MINOR_SEVENTH("chord.minorSeventh", 0, 3, 7, 10),
        /// The diminished triad with a minor seventh.
        HALF_DIMINISHED("chord.halfDiminished", 0, 3, 6, 10),
        /// The diminished triad with a diminished seventh.
        DIMINISHED_SEVENTH("chord.diminishedSeventh", 0, 3, 6, 9);

        private final String key;
        private final int intervals;

        Quality(final String key, final int... intervals) {
            this.key = key;
            var set = 0;
            for (final var interval : intervals) {
                set |= 1 << interval;
            }
            this.intervals = set;
        }

        /// {@return the key of the display name in the resource bundle, a pattern for the name of the root}
        public String getKey() {
            return this.key;
        }
    }

    /// Finds the chord some notes make up, in whatever octaves they are and however often they are doubled.
    ///
    /// @param midiNotes the MIDI note numbers
    /// @return the chord, or nothing if the notes make up none
    public static Optional<Chord> find(final Collection<Integer> midiNotes) {
        if (midiNotes.isEmpty()) {
            return Optional.empty();
        }

        final var bass = midiNotes.stream().mapToInt(Integer::intValue).min().orElseThrow() % SEMITONES_PER_OCTAVE;

        // A symmetric chord fits on several of its notes, so the lowest one is tried first
        for (var step = 0; step < SEMITONES_PER_OCTAVE; step++) {
            final var root = (bass + step) % SEMITONES_PER_OCTAVE;
            final var intervals = midiNotes.stream()
                    .mapToInt(note -> 1 << Math.floorMod(note - root, SEMITONES_PER_OCTAVE))
                    .reduce(0, (first, second) -> first | second);
            for (final var quality : Quality.values()) {
                if (quality.intervals == intervals) {
                    return Optional.of(new Chord(quality, root, bass));
                }
            }
        }
        return Optional.empty();
    }

    /// {@return the localized name, for example `C major`, with the lowest note behind a slash in an inversion}
    public String getName() {
        final var name = Messages.getString("note." + this.root);
        // German writes the root of a minor chord in lower case
        final var text = Messages.getString(this.quality.getKey()).formatted(name, name.toLowerCase());
        return this.bass == this.root ? text : text + "/" + Messages.getString("note." + this.bass);
    }
}
