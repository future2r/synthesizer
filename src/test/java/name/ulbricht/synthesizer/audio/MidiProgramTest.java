package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/// Tests the numbers of the General MIDI programs.
class MidiProgramTest {

    @Test
    void allProgramsAreListedInOrder() {
        final var programs = MidiProgram.getAll();

        assertEquals(MidiProgram.COUNT, programs.size());
        for (var number = 0; number < programs.size(); number++) {
            assertEquals(number, programs.get(number).number());
        }
    }

    @Test
    void numberIsPartOfTheKey() {
        assertEquals("midiProgram.0", MidiProgram.DEFAULT.getKey());
        assertEquals("midiProgram.127", new MidiProgram(127).getKey());
    }

    @Test
    void numbersOutsideTheStandardAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MidiProgram(-1));
        assertThrows(IllegalArgumentException.class, () -> new MidiProgram(MidiProgram.COUNT));
    }
}
