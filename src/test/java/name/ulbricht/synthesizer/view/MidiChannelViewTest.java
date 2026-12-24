package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.audio.MidiProgram;

/// Tests the values the picture of a MIDI channel shows.
class MidiChannelViewTest {

    @Test
    void programsAreShownInGroupsOfEight() {
        assertEquals(List.of(0, 0, 8, 120), List.of(0, 7, 8, 127).stream()
                .map(number -> MidiChannelView.getFirstProgram(new MidiProgram(number))).toList());
    }

    @Test
    void tuningIsTheDeviationFromTheDevice() {
        assertEquals(0, MidiChannelView.toCents(440));
        assertEquals(8, MidiChannelView.toCents(442));
        assertEquals(-101, MidiChannelView.toCents(415));
    }
}
