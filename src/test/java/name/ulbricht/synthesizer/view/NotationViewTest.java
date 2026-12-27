package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.view.NotationView.StaffNote;

/// Tests how notes are written on the staff.
class NotationViewTest {

    @Test
    void whiteKeysFollowEachOtherStepByStep() {
        // C4 to C5
        final var notes = NotationView.toStaffNotes(List.of(60, 62, 64, 65, 67, 69, 71, 72));
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), notes.stream().map(StaffNote::position).toList());
        assertTrue(notes.stream().allMatch(note -> note.accidental().isEmpty() && note.octaves() == 0));

        // The outermost lines: G2 and F5
        assertEquals(List.of(-10, 10), positions(43, 77));
    }

    @Test
    void outermostNotesAreWrittenCloserToTheMiddle() {
        // A0, C2, C6 and C8
        final var notes = NotationView.toStaffNotes(List.of(21, 36, 84, 108));
        assertEquals(List.of(-9, -14, 14, 14), notes.stream().map(StaffNote::position).toList());
        assertEquals(List.of(-2, 0, 0, 2), notes.stream().map(StaffNote::octaves).toList());
    }

    @Test
    void blackKeysAreRaisedWhiteOnes() {
        final var notes = NotationView.toStaffNotes(List.of(61, 66));
        assertEquals(List.of(0, 3), notes.stream().map(StaffNote::position).toList());
        assertFalse(notes.getFirst().accidental().isEmpty());
        assertEquals(notes.getFirst().accidental(), notes.getLast().accidental());

        // A white key next to its raised neighbor gets a sign of its own
        final var neighbors = NotationView.toStaffNotes(List.of(60, 61));
        assertEquals(List.of(0, 0), neighbors.stream().map(StaffNote::position).toList());
        assertFalse(neighbors.getFirst().accidental().isEmpty());
        assertNotEquals(neighbors.getFirst().accidental(), neighbors.getLast().accidental());
    }

    @Test
    void writtenNoteMatchesItsName() {
        // English calls the key between A and B a raised A, German a lowered H
        final var raised = "sharp".equals(Messages.getString("note.10.accidental"));
        assertEquals(raised, Messages.getString("note.10").endsWith("#"));
        assertEquals(raised ? List.of(5) : List.of(6), positions(70));
    }

    @Test
    void neighborsStandSideBySide() {
        assertEquals(List.of(0, 0, 0), sides(60, 64, 67));
        assertEquals(List.of(0, 1, 0), sides(60, 62, 64));
        assertEquals(List.of(0, 1, 2), sides(60, 61, 62));
    }

    @Test
    void closeAccidentalsStandInColumns() {
        assertEquals(List.of(0, 0, 0), accidentalColumns(60, 64, 67));
        // C#4, F#4 and G#4 are too close to each other, C#4 and C#5 are not
        assertEquals(List.of(2, 1, 0), accidentalColumns(61, 66, 68));
        assertEquals(List.of(0, 0), accidentalColumns(61, 73));
    }

    @Test
    void columnsKeepClearOfEachOther() {
        // Without many accidentals every column has its fixed place
        assertEquals(List.of(8.6, 12.4, 16.2), columnPositions(60, 86, 98));
        assertEquals(List.of(8.6, 12.4, 12.4), columnPositions(60, 35, 86));

        // Four accidentals in front of the first column, and the next one starts on the same line
        final var chords = List.of(List.of(75, 78, 80, 82, 87), List.of(75, 78, 80, 82, 87, 90, 92, 94, 99, 102),
                List.of(60, 87, 90, 92, 94), List.of(60, 25, 27, 30, 32, 87));
        for (final var chord : chords) {
            final var columns = NotationView.toColumns(NotationView.toStaffNotes(chord));
            assertEquals(chord.size(), columns.stream().mapToInt(column -> column.notes().size()).sum());
            for (final var column : columns) {
                final var accidentals = Collections.max(NotationView.toAccidentalColumns(column.notes()));
                final var start = column.x() - 1.65 - accidentals * 1.3 - 0.5;
                assertTrue(columns.stream().filter(other -> other.x() < column.x())
                        .allMatch(other -> other.end() < start), chord + ": " + columns);
            }
        }
    }

    private static List<Double> columnPositions(final Integer... midiNotes) {
        return NotationView.toColumns(NotationView.toStaffNotes(Stream.of(midiNotes).sorted().toList())).stream()
                .map(column -> Math.round(column.x() * 10) / 10.0).toList();
    }

    private static List<Integer> accidentalColumns(final Integer... midiNotes) {
        return NotationView.toAccidentalColumns(NotationView.toStaffNotes(List.of(midiNotes)));
    }

    private static List<Integer> positions(final Integer... midiNotes) {
        return NotationView.toStaffNotes(List.of(midiNotes)).stream().map(StaffNote::position).toList();
    }

    private static List<Integer> sides(final Integer... midiNotes) {
        return NotationView.toSides(NotationView.toStaffNotes(List.of(midiNotes)));
    }
}
