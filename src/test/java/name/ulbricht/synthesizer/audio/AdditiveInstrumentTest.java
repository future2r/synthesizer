package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/// Checks every instrument against the properties the rest of the synthesizer relies on.
class AdditiveInstrumentTest {

    @Test
    void everyInstrumentFitsIntoAVoice() {
        for (final var instrument : AdditiveInstrument.values()) {
            final var count = instrument.getPartials().size();
            assertTrue(count <= Voice.MAX_PARTIALS, instrument + " has " + count + " partials");
        }
    }

    @Test
    void noInstrumentExceedsFullScaleOnItsOwn() {
        for (final var instrument : AdditiveInstrument.values()) {
            final var peak = peakOfOneSecond(instrument);

            // Beyond full scale the limiter in the synthesizer would already cut a single note, and
            // every chord would be distorted
            assertTrue(peak <= 1.001, instrument + " reaches " + peak);
        }
    }

    @Test
    void everyInstrumentKeepsItsLevelAcrossTheKeyboard() {
        for (final var instrument : AdditiveInstrument.values()) {
            for (var note = Pitch.LOWEST_NOTE; note <= Pitch.HIGHEST_NOTE; note += 12) {
                final var peak = peakOfOneSecond(instrument, note);

                // On low notes the upper partials of a harpsichord have faded before they meet, which leaves
                // a third. On the highest notes partials are left out, which can pass full scale slightly.
                assertTrue(peak > 0.3 && peak < 1.05, instrument + " reaches " + peak + " on note " + note);
            }
        }
    }

    @Test
    void everyInstrumentIsAboutAsLoudAsTheOthers() {
        for (final var instrument : AdditiveInstrument.values()) {
            final var peak = peakOfOneSecond(instrument);

            // This is what the amplitudes are normalized for: selecting another instrument must change
            // the sound, not the volume. Scaling by the sum of the amplitudes instead would leave the
            // richer instruments at about half of full scale.
            assertTrue(peak > 0.8, instrument + " only reaches " + peak);
        }
    }

    /// Renders one second of A4 on an instrument and returns the largest amplitude.
    ///
    /// @param instrument the instrument to render
    /// @return the largest amplitude
    private static double peakOfOneSecond(final Instrument instrument) {
        return peakOfOneSecond(instrument, 69);
    }

    /// Renders one second of a note on an instrument and returns the largest amplitude.
    ///
    /// @param instrument the instrument to render
    /// @param note       the MIDI note number
    /// @return the largest amplitude
    private static double peakOfOneSecond(final Instrument instrument, final int note) {
        final var voice = new Voice();
        voice.start(note, Pitch.toFrequency(note, 440), instrument, 0);

        var peak = 0d;
        for (var frame = 0; frame < Synthesizer.SAMPLE_RATE; frame++) {
            peak = Math.max(peak, Math.abs(voice.render()));
        }

        return peak;
    }
}
