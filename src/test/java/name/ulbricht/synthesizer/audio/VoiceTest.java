package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/// Tests the life cycle and the amplitude ramps of a voice.
class VoiceTest {

    /// MIDI note number of A4.
    private static final int A4 = 69;

    @Test
    void freshVoiceIsSilentAndFree() {
        final var voice = new Voice();

        assertTrue(voice.isFree());
        assertEquals(Voice.FREE, voice.getNote());
        assertEquals(0, voice.render(Waveform.SINE));
    }

    @Test
    void noteStartsWithoutAStep() {
        final var voice = new Voice();
        voice.start(A4, 440, 0);

        assertFalse(voice.isFree());
        assertEquals(A4, voice.getNote());

        // Without the ramp the amplitude would already have passed 0.4 after half a millisecond,
        // which is the step that would be heard as a click
        assertTrue(renderPeak(voice, frames(0.0005)) < 0.1);
    }

    @Test
    void noteReachesFullScaleAfterTheAttack() {
        final var voice = new Voice();
        voice.start(A4, 440, 0);

        // 20 ms is far beyond the attack time
        assertEquals(1, renderPeak(voice, frames(0.020)), 0.01);
    }

    @Test
    void releasedNoteFadesOutAndFreesTheVoice() {
        final var voice = new Voice();
        voice.start(A4, 440, 0);
        renderPeak(voice, frames(0.020));

        voice.release();
        assertFalse(voice.isFree());

        // 100 ms is beyond the release time
        assertTrue(renderPeak(voice, frames(0.100)) > 0, "the note has to keep sounding while it fades out");

        assertTrue(voice.isFree());
        assertEquals(Voice.FREE, voice.getNote());
        assertEquals(0, voice.render(Waveform.SINE));
    }

    @Test
    void voicePlaysTheFrequencyItWasStartedWith() {
        final var voice = new Voice();
        voice.start(A4, 440, 0);

        // Skip the attack, so that the amplitude no longer changes
        renderPeak(voice, frames(0.020));

        // Count the rising zero crossings of one second of audio, which is one per period
        var periods = 0;
        var previous = voice.render(Waveform.SINE);

        for (var frame = 1; frame < frames(1); frame++) {
            final var sample = voice.render(Waveform.SINE);
            if (previous < 0 && sample >= 0)
                periods++;
            previous = sample;
        }

        assertEquals(440, periods, 1);
    }

    /// Returns the number of frames a duration consists of.
    ///
    /// @param seconds the duration in seconds
    /// @return the number of frames
    private static int frames(final double seconds) {
        return (int) Math.round(seconds * Synthesizer.SAMPLE_RATE);
    }

    /// Renders a number of frames and returns the largest amplitude among them.
    ///
    /// @param voice  the voice to render
    /// @param frames the number of frames to render
    /// @return the largest amplitude
    private static double renderPeak(final Voice voice, final int frames) {
        var peak = 0d;

        for (var frame = 0; frame < frames; frame++) {
            peak = Math.max(peak, Math.abs(voice.render(Waveform.SINE)));
        }

        return peak;
    }
}
