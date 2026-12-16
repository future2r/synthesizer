package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/// Tests the life cycle, the partials and the amplitude ramps of a voice.
class VoiceTest {

    /// MIDI note number of A4.
    private static final int A4 = 69;

    /// Frequency of A4 in Hertz at the standard concert pitch.
    private static final double A4_FREQUENCY = 440;

    /// An envelope with a short rise and fall, so that the tests spend no time waiting for it.
    private static final Envelope PLAIN = new Envelope(0.005, 0.060);

    /// An instrument consisting of a single sine that does not fade.
    private static final Instrument SINE = instrument(PLAIN, new Partial(1, 1));

    @Test
    void freshVoiceIsSilentAndFree() {
        final var voice = new Voice();

        assertTrue(voice.isFree());
        assertEquals(Voice.FREE, voice.getNote());
        assertEquals(0, voice.render());
    }

    @Test
    void noteStartsWithoutAStep() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, SINE, 0);

        assertFalse(voice.isFree());
        assertEquals(A4, voice.getNote());

        // Without the ramp the amplitude would already have passed 0.4 after half a millisecond,
        // which is the step that would be heard as a click
        assertTrue(renderPeak(voice, frames(0.0005)) < 0.1);
    }

    @Test
    void noteReachesFullScaleAfterTheAttack() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, SINE, 0);

        // 20 ms is far beyond the attack time
        assertEquals(1, renderPeak(voice, frames(0.020)), 0.01);
    }

    @Test
    void releasedNoteFadesOutAndFreesTheVoice() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, SINE, 0);
        renderPeak(voice, frames(0.020));

        voice.release();
        assertFalse(voice.isFree());

        // 100 ms is beyond the release time
        assertTrue(renderPeak(voice, frames(0.100)) > 0, "the note has to keep sounding while it fades out");

        assertTrue(voice.isFree());
        assertEquals(Voice.FREE, voice.getNote());
        assertEquals(0, voice.render());
    }

    @Test
    void noteOnASoundingVoiceRisesFromSilence() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, SINE, 0);
        renderPeak(voice, frames(0.020));

        voice.start(A4 + 1, A4_FREQUENCY, SINE, 1);
        assertTrue(renderPeak(voice, frames(0.0005)) < 0.1);
    }

    @Test
    void voicePlaysTheFrequencyItWasStartedWith() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, SINE, 0);

        // Skip the attack, so that the amplitude no longer changes
        renderPeak(voice, frames(0.020));

        assertEquals(A4_FREQUENCY, countPeriods(voice, frames(1)), 1);
    }

    @Test
    void decayTimeIsTheTimeToSixtyDecibelsDown() {
        final var decayTime = 0.100;

        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, instrument(PLAIN, new Partial(1, 1, decayTime)), 0);

        // Two windows exactly one decay time apart. Comparing them measures the decay itself rather
        // than absolute amplitudes, which the attack ramp would distort at the beginning of the note.
        renderPeak(voice, frames(0.005));
        final var before = renderPeak(voice, frames(0.010));

        renderPeak(voice, frames(decayTime - 0.010));
        final var after = renderPeak(voice, frames(0.010));

        // 60 decibels are a factor of 1000
        assertEquals(1000, before / after, 20);
    }

    @Test
    void everyPartialFadesAtItsOwnPace() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, instrument(PLAIN,
                new Partial(1, 1),              // the fundamental stays
                new Partial(4, 1, 0.050)), 0);  // the upper partial is gone in a moment

        // Both partials sound, so their sum passes what the fundamental alone could reach
        assertTrue(renderPeak(voice, frames(0.010)) > 1.2);

        // Half a second later only the fundamental is left, at exactly its own amplitude
        renderPeak(voice, frames(0.500));
        assertEquals(1, renderPeak(voice, frames(0.010)), 0.01);
    }

    @Test
    void partialsAboveNyquistAreLeftOut() {
        final var nyquist = Synthesizer.SAMPLE_RATE / 2;

        // 100 x 440 Hz is far above half the sample rate. Rendered anyway it would not be a tone too
        // high to hear but a wrong one folded back down, so it has to be left out entirely.
        final var tooHigh = new Voice();
        tooHigh.start(A4, A4_FREQUENCY, instrument(PLAIN, new Partial(1, 1), new Partial(100, 1)), 0);
        renderPeak(tooHigh, frames(0.020));

        assertTrue(100 * A4_FREQUENCY > nyquist, "the test relies on this partial being too high");
        assertEquals(1, renderPeak(tooHigh, frames(0.010)), 0.01);
        assertEquals(A4_FREQUENCY, countPeriods(tooHigh, frames(1)), 1);

        // 50 x 440 Hz still fits below half the sample rate and therefore has to be rendered
        final var stillFits = new Voice();
        stillFits.start(A4, A4_FREQUENCY, instrument(PLAIN, new Partial(1, 1), new Partial(50, 1)), 0);
        renderPeak(stillFits, frames(0.020));

        assertTrue(50 * A4_FREQUENCY < nyquist, "the test relies on this partial still fitting");
        assertTrue(renderPeak(stillFits, frames(0.010)) > 1.2);
    }

    @Test
    void voiceFreesItselfWhenAllPartialsHaveDied() {
        final var voice = new Voice();
        voice.start(A4, A4_FREQUENCY, instrument(PLAIN, new Partial(1, 1, 0.050)), 0);

        // Nobody releases the key. The note is over all the same, because nothing is left of it.
        renderPeak(voice, frames(1));

        assertTrue(voice.isFree());
        assertEquals(Voice.FREE, voice.getNote());
        assertEquals(0, voice.getLoudness());
    }

    @Test
    void renderingEveryVoiceIsFasterThanRealTime() {
        // The worst case the design allows: every voice in use, every one of them carrying as many
        // partials as a voice can hold, and none of them fading away during the measurement.
        final var richest = instrument(PLAIN,
                Partial.series(Voice.MAX_PARTIALS, number -> number, _ -> 1.0 / Voice.MAX_PARTIALS, _ -> 0));

        final var voices = new Voice[16];
        for (var index = 0; index < voices.length; index++) {
            voices[index] = new Voice();
            voices[index].start(60 + index, Pitch.toFrequency(60 + index, A4_FREQUENCY), richest, index);
        }

        // The fastest of several rounds counts: other programs can slow a round down, but none can make
        // it faster than the code allows
        final var frameCount = frames(0.5);
        var fastest = Long.MAX_VALUE;
        var sum = 0d;
        for (var round = 0; round < 10; round++) {
            final var startedAt = System.nanoTime();
            for (var frame = 0; frame < frameCount; frame++) {
                for (final var voice : voices) {
                    sum += voice.render();
                }
            }
            fastest = Math.min(fastest, System.nanoTime() - startedAt);
        }

        // The audio hardware sets the deadline, half of it leaves room for a slow machine
        final var audioTime = (long) (frameCount / Synthesizer.SAMPLE_RATE * 1e9);
        assertTrue(fastest < audioTime / 2,
                "rendering %.2f s of audio took %.2f s (sum %f)".formatted(audioTime / 1e9, fastest / 1e9, sum));
    }

    /// Creates an instrument for a test.
    ///
    /// @param envelope the course the amplitude of a note takes
    /// @param partials the sines the instrument is built from, not normalized
    /// @return the instrument
    private static Instrument instrument(final Envelope envelope, final Partial... partials) {
        return instrument(envelope, List.of(partials));
    }

    /// Creates an instrument for a test.
    ///
    /// @param envelope the course the amplitude of a note takes
    /// @param partials the sines the instrument is built from, not normalized
    /// @return the instrument
    private static Instrument instrument(final Envelope envelope, final List<Partial> partials) {
        return new Instrument() {

            @Override
            public String getKey() {
                return "instrument.test";
            }

            @Override
            public List<Partial> getPartials() {
                return partials;
            }

            @Override
            public Envelope getEnvelope() {
                return envelope;
            }
        };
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
            peak = Math.max(peak, Math.abs(voice.render()));
        }

        return peak;
    }

    /// Renders a number of frames and returns how many periods they contain.
    ///
    /// Counts the rising zero crossings, of which a periodic signal has exactly one per period.
    ///
    /// @param voice  the voice to render
    /// @param frames the number of frames to render
    /// @return the number of periods
    private static int countPeriods(final Voice voice, final int frames) {
        var periods = 0;
        var previous = voice.render();

        for (var frame = 1; frame < frames; frame++) {
            final var sample = voice.render();
            if (previous < 0 && sample >= 0) {
                periods++;
            }
            previous = sample;
        }

        return periods;
    }
}
