package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.Chord.Quality;

/// Tests the recognition of chords.
class ChordTest {

    @Test
    void chordIsFoundInAnyOctaveAndWithDoubledNotes() {
        final var major = Optional.of(new Chord(Quality.MAJOR, 0, 0));
        assertEquals(major, Chord.find(List.of(60, 64, 67)));
        assertEquals(major, Chord.find(List.of(36, 55, 60, 72, 88)));
        assertEquals(Optional.of(new Chord(Quality.MINOR, 9, 9)), Chord.find(List.of(57, 60, 64)));
        assertEquals(Optional.of(new Chord(Quality.MAJOR_SEVENTH, 2, 2)), Chord.find(List.of(50, 54, 57, 61)));
    }

    @Test
    void inversionKeepsItsRoot() {
        assertEquals(Optional.of(new Chord(Quality.MAJOR, 0, 4)), Chord.find(List.of(64, 67, 72)));
        assertEquals(Optional.of(new Chord(Quality.SEVENTH, 7, 11)), Chord.find(List.of(59, 62, 65, 67)));
    }

    @Test
    void lowestNoteDecidesBetweenChordsOfTheSameNotes() {
        assertEquals(Optional.of(new Chord(Quality.SUSPENDED_SECOND, 0, 0)), Chord.find(List.of(60, 62, 67)));
        assertEquals(Optional.of(new Chord(Quality.SUSPENDED_FOURTH, 7, 7)), Chord.find(List.of(55, 60, 62)));
        assertEquals(Optional.of(new Chord(Quality.AUGMENTED, 4, 4)), Chord.find(List.of(64, 68, 72)));
        assertEquals(Optional.of(new Chord(Quality.DIMINISHED_SEVENTH, 3, 3)), Chord.find(List.of(63, 66, 69, 72)));
    }

    @Test
    void otherNotesAreNoChord() {
        assertEquals(Optional.empty(), Chord.find(List.of()));
        assertEquals(Optional.empty(), Chord.find(List.of(60)));
        assertEquals(Optional.empty(), Chord.find(List.of(60, 72)));
        assertEquals(Optional.empty(), Chord.find(List.of(60, 61, 62)));
    }

    @Test
    void nameContainsRootAndLowestNote() {
        final var root = Messages.getString("note.9");
        final var name = Messages.getString("chord.minor").formatted(root, root.toLowerCase(Locale.ROOT));
        assertEquals(name, new Chord(Quality.MINOR, 9, 9).getName());
        assertEquals(name + "/" + Messages.getString("note.0"), new Chord(Quality.MINOR, 9, 0).getName());
    }
}
