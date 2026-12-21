package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javax.sound.midi.ShortMessage;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.audio.RecordingMidiDevice.Message;

/// Tests the messages sent to a MIDI device, which records them instead of sounding.
class MidiOutputTest {

    /// MIDI note number of middle C.
    private static final int C4 = 60;

    private final RecordingMidiDevice device = new RecordingMidiDevice("Test synthesizer");
    private final MidiOutput output = new MidiOutput(this.device);

    @Test
    void nameIsTheNameOfTheDevice() {
        assertEquals("Test synthesizer", this.output.getName());
    }

    @Test
    void openingSendsTheSettings() {
        this.output.setProgram(new MidiProgram(40));
        this.output.setVolume(1);
        this.output.setBalance(-1);
        this.output.setConcertPitch(440);
        assertTrue(this.device.getMessages().isEmpty(), "nothing is sent while the device is closed");

        this.output.open();

        assertTrue(this.device.isOpen());
        assertTrue(this.output.isOpen());
        assertEquals(List.of(
                // Pitch bend range of two semitones, then no parameter selected
                control(101, 0), control(100, 0), control(6, 2), control(38, 0), control(101, 127), control(100, 127),
                message(ShortMessage.PROGRAM_CHANGE, 40, 0),
                control(7, 127),
                control(10, 0),
                message(ShortMessage.PITCH_BEND, 0, 64)), this.device.getMessages());
    }

    @Test
    void notesAreSentOnTheFirstChannel() {
        this.output.open();
        this.device.clearMessages();

        this.output.noteOn(C4);
        this.output.noteOff(C4);

        assertEquals(List.of(message(ShortMessage.NOTE_ON, C4, MidiOutput.VELOCITY),
                message(ShortMessage.NOTE_OFF, C4, 0)), this.device.getMessages());
    }

    @Test
    void settingsChangedWhileOpenAreSentAtOnce() {
        this.output.open();
        this.device.clearMessages();

        this.output.setProgram(new MidiProgram(19));
        this.output.setVolume(0.25);
        this.output.setBalance(1);
        this.output.setConcertPitch(415);

        assertEquals(List.of(message(ShortMessage.PROGRAM_CHANGE, 19, 0), control(7, 64), control(10, 127),
                pitchBend(MidiOutput.toPitchBend(415))), this.device.getMessages());
    }

    @Test
    void closingSilencesTheNotesAndReleasesTheDevice() {
        this.output.open();
        this.output.noteOn(C4);
        this.device.clearMessages();

        this.output.close();

        assertEquals(List.of(control(123, 0)), this.device.getMessages());
        assertFalse(this.device.isOpen());
        assertFalse(this.output.isOpen());

        // Notes after closing go nowhere
        this.output.noteOn(C4);
        assertEquals(1, this.device.getMessages().size());
    }

    @Test
    void deviceThatCannotBeOpenedIsReported() {
        final var output = new MidiOutput(new RecordingMidiDevice("Busy", false));

        assertThrows(IllegalStateException.class, output::open);
        assertFalse(output.isOpen());
        output.noteOn(C4);
    }

    @Test
    void volumeIsALinearAmplitude() {
        // The device takes the square of the controller value as its gain
        assertEquals(0, MidiOutput.toVolume(0));
        assertEquals(64, MidiOutput.toVolume(0.25));
        assertEquals(127, MidiOutput.toVolume(1));
        assertEquals(127, MidiOutput.toVolume(2));
    }

    @Test
    void balanceReachesBothEndsAndTheCenter() {
        assertEquals(0, MidiOutput.toPan(-1));
        assertEquals(32, MidiOutput.toPan(-0.5));
        assertEquals(64, MidiOutput.toPan(0));
        assertEquals(127, MidiOutput.toPan(1));
    }

    @Test
    void concertPitchBendsByItsDistanceTo440Hz() {
        assertEquals(8192, MidiOutput.toPitchBend(440));
        // 415 Hz is one semitone lower, half of the range of two semitones
        assertEquals(4096, MidiOutput.toPitchBend(415.3047), 1);
        assertEquals(12288, MidiOutput.toPitchBend(466.1638), 1);
        // Out of range values are held at the ends
        assertEquals(0, MidiOutput.toPitchBend(300));
        assertEquals(16383, MidiOutput.toPitchBend(600));
    }

    private static Message control(final int controller, final int value) {
        return message(ShortMessage.CONTROL_CHANGE, controller, value);
    }

    private static Message pitchBend(final int value) {
        return message(ShortMessage.PITCH_BEND, value & 127, value >> 7);
    }

    private static Message message(final int command, final int data1, final int data2) {
        return new Message(command, MidiOutput.CHANNEL, data1, data2);
    }
}
