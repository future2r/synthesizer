package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.SpectrumSnapshot;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

/// Tests that the settings reach the synthesizer and the preferences, which are kept in memory. The
/// synthesizer is never started, so nothing is played.
class MainViewModelTest {

    /// MIDI note number of A4.
    private static final int A4 = 69;

    private final int[] notes = new int[SpectrumSnapshot.getCapacity()];
    private final double[] frequencies = new double[this.notes.length];
    private final double[] levels = new double[this.notes.length];

    private final Synthesizer synthesizer = new Synthesizer();
    private MainViewModel viewModel;

    @BeforeEach
    void createViewModel() {
        InMemoryPreferencesFactory.reset();
        this.viewModel = new MainViewModel(this.synthesizer);
    }

    @Test
    void settingsAreRestored() {
        this.viewModel.setInstrument(AdditiveInstrument.PIANO);
        this.viewModel.setVolume(0.7);
        this.viewModel.setBalance(-0.4);
        this.viewModel.setConcertPitch(ConcertPitch.VERDI);
        this.viewModel.setShowKeyLabels(false);
        this.viewModel.close();

        final var restored = new MainViewModel(this.synthesizer);
        assertEquals(AdditiveInstrument.PIANO, restored.getInstrument());
        assertEquals(0.7, restored.getVolume());
        assertEquals(-0.4, restored.getBalance());
        assertEquals(ConcertPitch.VERDI, restored.getConcertPitch());
        assertFalse(restored.isShowKeyLabels());
    }

    @Test
    void firstStartUsesTheDefaults() {
        assertDefaults(this.viewModel);
    }

    @Test
    void unusableSettingsAreIgnored() {
        final var preferences = Preferences.userRoot().node(MainViewModel.NODE);
        for (final var value : List.of("7", "-7", "NaN", "loud", "")) {
            for (final var name : List.of("instrument", "volume", "balance", "concertPitch", "showKeyLabels")) {
                preferences.put(name, value);
            }
            assertDefaults(new MainViewModel(this.synthesizer));
        }
    }

    private static void assertDefaults(final MainViewModel viewModel) {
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

        final var left = new float[this.viewModel.getSampleFrames()];
        final var right = new float[left.length];
        assertEquals(left.length, this.viewModel.readWaveform(left, right));
        assertEquals(0, peak(left), 0.001);
        assertEquals(0.6, peak(right), 0.005);
    }

    @Test
    void waveformWindowLooksBackAPeriodOfTheLowestNote() {
        // 20 ms are shown; A0 at the lowest concert pitch takes 1851 frames for one period
        assertEquals(960, this.viewModel.getDisplayFrames());
        assertTrue(this.viewModel.getSampleFrames() >= 960 + 1851);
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
