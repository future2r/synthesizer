package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

import javax.sound.midi.ShortMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.MidiProgram;
import name.ulbricht.synthesizer.audio.RecordingMidiDevice;
import name.ulbricht.synthesizer.audio.RecordingMidiDevice.Message;
import name.ulbricht.synthesizer.audio.SpectrumSnapshot;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;
import name.ulbricht.synthesizer.audio.WaveformBuffer;

/// Tests that the settings reach the synthesizer and the preferences, which are kept in memory. The
/// synthesizer is never started, so nothing is played.
class MainViewModelTest {

    /// MIDI note number of A4.
    private static final int A4 = 69;

    private final int[] notes = new int[SpectrumSnapshot.getCapacity()];
    private final double[] frequencies = new double[this.notes.length];
    private final double[] levels = new double[this.notes.length];

    private final Synthesizer synthesizer = new Synthesizer();
    private final RecordingMidiDevice device = new RecordingMidiDevice("Test synthesizer");
    private final List<MidiOutput> midiOutputs = List.of(new MidiOutput(this.device));
    private final SoundSource midi = new SoundSource.Midi(this.midiOutputs.getFirst());
    private MainViewModel viewModel;

    @BeforeEach
    void createViewModel() {
        InMemoryPreferencesFactory.reset();
        this.viewModel = new MainViewModel(this.synthesizer, this.midiOutputs);
    }

    @Test
    void settingsAreRestored() {
        this.viewModel.setInstrument(AdditiveInstrument.PIANO);
        this.viewModel.setVolume(0.7);
        this.viewModel.setBalance(-0.4);
        this.viewModel.setConcertPitch(ConcertPitch.VERDI);
        this.viewModel.setShowKeyLabels(false);
        this.viewModel.close();

        final var restored = new MainViewModel(this.synthesizer, this.midiOutputs);
        assertEquals(AdditiveInstrument.PIANO, restored.getInstrument());
        assertEquals(0.7, restored.getVolume());
        assertEquals(-0.4, restored.getBalance());
        assertEquals(ConcertPitch.VERDI, restored.getConcertPitch());
        assertFalse(restored.isShowKeyLabels());
    }

    @Test
    void midiSettingsAreRestored() {
        this.viewModel.setSoundSource(this.midi);
        this.viewModel.setMidiProgram(new MidiProgram(73));
        this.viewModel.close();

        final var restored = new MainViewModel(this.synthesizer, this.midiOutputs);
        assertEquals(this.midi, restored.getSoundSource());
        assertTrue(restored.isMidi());
        assertEquals(new MidiProgram(73), restored.getMidiProgram());
    }

    @Test
    void deviceThatIsGoneFallsBackToTheAdditiveSynthesis() {
        this.viewModel.setSoundSource(this.midi);
        this.viewModel.close();

        final var restored = new MainViewModel(this.synthesizer, List.of());
        assertEquals(SoundSource.ADDITIVE, restored.getSoundSource());
        assertFalse(restored.isMidi());
    }

    @Test
    void firstStartUsesTheDefaults() {
        assertDefaults(this.viewModel);
        assertEquals(List.of(SoundSource.ADDITIVE, this.midi), this.viewModel.getSoundSources());
        assertEquals(MidiProgram.COUNT, this.viewModel.getMidiPrograms().size());
    }

    @Test
    void unusableSettingsAreIgnored() {
        final var preferences = Preferences.userRoot().node(MainViewModel.NODE);
        for (final var value : List.of("7", "-7", "NaN", "loud", "")) {
            for (final var name : List.of("soundSource", "instrument", "volume", "balance", "concertPitch",
                    "showKeyLabels")) {
                preferences.put(name, value);
            }
            assertDefaults(new MainViewModel(this.synthesizer, this.midiOutputs));
        }
        for (final var value : List.of("128", "-1", "piano", "")) {
            preferences.put("midiProgram", value);
            assertEquals(MidiProgram.DEFAULT, new MainViewModel(this.synthesizer, this.midiOutputs).getMidiProgram());
        }
    }

    @Test
    void keysPlayOnTheSelectedMidiDevice() {
        this.viewModel.startMidi();
        this.viewModel.setSoundSource(this.midi);
        assertTrue(this.device.isOpen());
        this.device.clearMessages();

        this.viewModel.noteOn(A4);
        assertEquals(0, renderAndReadSpectrum(), "the additive synthesizer stays silent");
        this.viewModel.noteOff(A4);

        assertEquals(List.of(new Message(ShortMessage.NOTE_ON, 0, A4, 100),
                new Message(ShortMessage.NOTE_OFF, 0, A4, 0)),
                this.device.getMessages());
    }

    @Test
    void midiDeviceIsOpenedOnlyOnceStarted() {
        this.viewModel.setSoundSource(this.midi);
        assertFalse(this.device.isOpen());

        this.viewModel.startMidi();
        assertTrue(this.device.isOpen());

        this.viewModel.close();
        assertFalse(this.device.isOpen());
    }

    @Test
    void switchingTheSourceReleasesTheHeldNotesWhereTheySound() {
        this.viewModel.startMidi();
        this.viewModel.noteOn(A4);
        assertEquals(1, renderAndReadSpectrum());

        this.viewModel.setSoundSource(this.midi);
        assertEquals(0, renderAndReadSpectrum());

        this.viewModel.noteOn(A4 + 12);
        this.device.clearMessages();
        this.viewModel.setSoundSource(SoundSource.ADDITIVE);

        // Both keys are still held, so both are released, and closing the device silences it once more
        assertEquals(List.of(new Message(ShortMessage.NOTE_OFF, 0, A4, 0),
                new Message(ShortMessage.NOTE_OFF, 0, A4 + 12, 0),
                new Message(ShortMessage.CONTROL_CHANGE, 0, 123, 0)), this.device.getMessages());
        assertFalse(this.device.isOpen());
    }

    @Test
    void onlyNotesOfTheMidiDeviceAreRemembered() {
        final var history = this.viewModel.getNoteHistory();
        this.viewModel.noteOn(A4);
        assertEquals(List.of(), history.getEntries());

        // The key is still down, but the device does not play its note
        this.viewModel.setSoundSource(this.midi);
        assertEquals(List.of(), history.getHeldNotes());

        this.viewModel.noteOn(A4 + 3);
        assertEquals(List.of(A4 + 3), history.getHeldNotes());
        this.viewModel.noteOff(A4 + 3);
        assertEquals(List.of(), history.getHeldNotes());
        assertEquals(1, history.getEntries().size());

        this.viewModel.setSoundSource(SoundSource.ADDITIVE);
        assertEquals(List.of(), history.getEntries());
    }

    @Test
    void settingsReachTheMidiDevice() {
        this.viewModel.setVolume(1);
        this.viewModel.setBalance(1);
        this.viewModel.startMidi();
        this.viewModel.setSoundSource(this.midi);
        assertTrue(this.device.getMessages().contains(new Message(ShortMessage.CONTROL_CHANGE, 0, 7, 127)));
        assertTrue(this.device.getMessages().contains(new Message(ShortMessage.CONTROL_CHANGE, 0, 10, 127)));
        this.device.clearMessages();

        this.viewModel.setMidiProgram(new MidiProgram(19));
        this.viewModel.setConcertPitch(ConcertPitch.STANDARD);
        this.viewModel.setConcertPitch(ConcertPitch.BAROQUE);

        final var messages = this.device.getMessages();
        assertEquals(new Message(ShortMessage.PROGRAM_CHANGE, 0, 19, 0), messages.getFirst());
        assertEquals(ShortMessage.PITCH_BEND, messages.getLast().command());
        assertTrue(messages.getLast().data2() < 64, "415 Hz bends down");
    }

    @Test
    void deviceThatCannotBeOpenedIsReported() {
        final var busy = new MidiOutput(new RecordingMidiDevice("Busy", false));
        final var viewModel = new MainViewModel(this.synthesizer, List.of(busy));
        final var failures = new ArrayList<String>();
        viewModel.setOnMidiFailure(failures::add);
        viewModel.startMidi();

        viewModel.setSoundSource(new SoundSource.Midi(busy));

        assertEquals(List.of("Busy"), failures);
        assertFalse(busy.isOpen());
    }

    private static void assertDefaults(final MainViewModel viewModel) {
        assertEquals(SoundSource.ADDITIVE, viewModel.getSoundSource());
        assertFalse(viewModel.isMidi());
        assertEquals(MidiProgram.DEFAULT, viewModel.getMidiProgram());
        assertEquals(AdditiveInstrument.SINE, viewModel.getInstrument());
        assertEquals(0.3, viewModel.getVolume());
        assertEquals(0, viewModel.getBalance());
        assertEquals(ConcertPitch.STANDARD, viewModel.getConcertPitch());
        assertTrue(viewModel.isShowKeyLabels());
    }

    @Test
    void concertPitchAppliesToTheNotesPlayedFromThenOn() {
        this.viewModel.setConcertPitch(ConcertPitch.BAROQUE);
        this.viewModel.noteOn(A4);
        this.viewModel.setConcertPitch(ConcertPitch.ORCHESTRA);
        this.viewModel.noteOn(A4 + 12);

        assertEquals(2, renderAndReadSpectrum());
        assertEquals(A4, this.notes[0]);
        assertEquals(415, this.frequencies[0], 1e-6);
        assertEquals(884, this.frequencies[1], 1e-6);
    }

    @Test
    void instrumentIsPassedOn() {
        this.viewModel.setInstrument(AdditiveInstrument.ORGAN);
        this.viewModel.noteOn(A4);

        assertEquals(AdditiveInstrument.ORGAN.getPartials().size(), renderAndReadSpectrum());
    }

    @Test
    void releasedNoteFallsSilent() {
        this.viewModel.noteOn(A4);
        assertEquals(1, renderAndReadSpectrum());

        this.viewModel.noteOff(A4);
        assertEquals(0, renderAndReadSpectrum());
    }

    @Test
    void volumeAndBalanceArePassedOn() {
        this.viewModel.setVolume(0.6);
        this.viewModel.setBalance(1);
        this.viewModel.noteOn(A4);
        renderAndReadSpectrum();

        // The latest samples only, because both settings take a moment to reach their value
        final var left = new float[4800];
        final var right = new float[left.length];
        assertEquals(left.length, this.viewModel.readWaveform(left, right));
        assertEquals(0, peak(left), 0.001);
        assertEquals(0.6, peak(right), 0.005);
    }

    @Test
    void waveformWindowLooksBackAPeriodOfTheLowestPartial() {
        // A0 at the lowest concert pitch takes 1851 frames for one period, which is the least to look back
        assertEquals(1852, this.viewModel.getLookBackFrames(440));
        assertEquals(4801, this.viewModel.getLookBackFrames(10));

        // Up to 200 ms are shown, and a bell has a partial an octave below its fundamental. The buffer holds
        // some blocks more, so that the writer does not catch up with the reader
        assertEquals(9600 + 3702 + 1, this.viewModel.getSampleFrames(), 1);
        assertTrue(this.viewModel.getSampleFrames() < WaveformBuffer.getCapacity() - 2000);
    }

    @Test
    void lowestFrequencyIsTheOneOfTheLowestSoundingPartial() {
        assertEquals(0, this.viewModel.readLowestFrequency());

        this.viewModel.noteOn(A4 + 12);
        this.viewModel.noteOn(A4);
        renderAndReadSpectrum();
        assertEquals(440, this.viewModel.readLowestFrequency(), 0.01);

        this.viewModel.noteOff(A4);
        renderAndReadSpectrum();
        assertEquals(880, this.viewModel.readLowestFrequency(), 0.01);
    }

    private int renderAndReadSpectrum() {
        SynthesizerRendering.render(this.synthesizer, 0.3);
        return this.viewModel.readSpectrum(this.notes, this.frequencies, this.levels);
    }

    private static double peak(final float[] samples) {
        var peak = 0d;
        for (final var sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        return peak;
    }
}
