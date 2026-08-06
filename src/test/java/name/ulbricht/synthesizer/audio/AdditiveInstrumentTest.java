package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.Messages;

/// Checks every instrument against the properties the rest of the synthesizer relies on.
class AdditiveInstrumentTest {

    private Locale defaultLocale;

    @BeforeEach
    void rememberLocale() {
        this.defaultLocale = Locale.getDefault();
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(this.defaultLocale);
    }

    @Test
    void everyInstrumentHasANameInEveryLanguage() {
        for (final var locale : List.of(Locale.ENGLISH, Locale.GERMAN)) {
            Locale.setDefault(locale);

            for (final var instrument : AdditiveInstrument.values()) {
                // A missing key throws, which is the point: an instrument without a translation would
                // otherwise only show up as an empty entry in the choice box
                final var name = Messages.getString(instrument.getKey());
                assertFalse(name.isBlank(), instrument + " has no name in " + locale);
            }
        }
    }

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
    void everyInstrumentIsAboutAsLoudAsTheOthers() {
        for (final var instrument : AdditiveInstrument.values()) {
            final var peak = peakOfOneSecond(instrument);

            // This is what the amplitudes are normalized for: selecting another instrument must change
            // the sound, not the volume. Scaling by the sum of the amplitudes instead would leave the
            // richer instruments down here at a quarter of full scale.
            assertTrue(peak > 0.5, instrument + " only reaches " + peak);
        }
    }

    /// Renders one second of A4 on an instrument and returns the largest amplitude.
    ///
    /// @param instrument the instrument to render
    /// @return the largest amplitude
    private static double peakOfOneSecond(final Instrument instrument) {
        final var voice = new Voice();
        voice.start(69, 440, instrument, 0);

        var peak = 0d;
        for (var frame = 0; frame < Synthesizer.SAMPLE_RATE; frame++) {
            peak = Math.max(peak, Math.abs(voice.render()));
        }

        return peak;
    }
}
