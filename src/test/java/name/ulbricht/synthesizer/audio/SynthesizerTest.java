package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/// Tests how the notes are spread over the voices and mixed. Nothing is played: the blocks are rendered
/// directly, the audio output is never opened.
class SynthesizerTest {

    /// MIDI note number of A4.
    private static final int A4 = 69;

    /// Time in seconds after which volume and balance have reached their target values.
    private static final double GLIDE_TIME = 0.3;

    private final Synthesizer synthesizer = new Synthesizer();

    @Test
    void missingAudioOutputIsReportedAsDocumented() {
        // No device offers a line with 99 channels, so nothing is opened. This is what a computer without
        // any audio device answers to every format.
        final var format = new AudioFormat(Synthesizer.SAMPLE_RATE, 16, 99, true, false);

        assertThrows(IllegalStateException.class, () -> Synthesizer.openLine(format));
    }

    @Test
    void closingWithoutStartingDoesNothing() {
        this.synthesizer.close();
        noteOn(A4);
        render(GLIDE_TIME);

        assertTrue(peak(readLeft()) > 0, "the volume has been faded out");
    }

    @Test
    void closingFadesOutAndFinishesTheLine() {
        final var line = new FakeLine(false);
        this.synthesizer.start(line.proxy());
        noteOn(A4);
        line.awaitSound();

        this.synthesizer.close();
        assertTrue(peak(readLeft(10)) < 0.01, "the sound has not been faded out");
        assertEquals(List.of("start", "drain", "stop", "close"), line.calls());

        // Nothing is left to close
        this.synthesizer.close();
        assertEquals(4, line.calls().size());
    }

    @Test
    @Timeout(20)
    void closingEndsEvenIfTheDeviceTakesNoData() {
        final var line = new FakeLine(true);
        this.synthesizer.start(line.proxy());

        this.synthesizer.close();
        // Draining would wait forever as well
        assertEquals(List.of("start", "stop", "close"), line.calls());
    }

    @Test
    void synthesizerSoundsAgainAfterARestart() {
        this.synthesizer.start(new FakeLine(false).proxy());
        this.synthesizer.close();

        noteOn(A4);
        final var line = new FakeLine(false);
        this.synthesizer.start(line.proxy());
        line.awaitSound();
        this.synthesizer.close();
    }

    @Test
    void failingDeviceDoesNotOccupyAProcessor() {
        final var line = new FakeLine(false);
        line.failed = true;
        this.synthesizer.start(line.proxy());
        // Takes at least 60 ms, the time of 12 blocks. Without a pause there would be thousands.
        this.synthesizer.close();

        assertTrue(line.writes < 500, "blocks written: " + line.writes);
    }

    @Test
    void noteReleasedWithinTheSameBlockIsHeard() {
        render(GLIDE_TIME);
        noteOn(A4);
        this.synthesizer.noteOff(A4);
        noteOn(A4 + 1);
        render(0.02);
        assertTrue(peak(readLeft()) > 0.1);
        assertEquals(Set.of(A4, A4 + 1), soundingNotes());

        render(GLIDE_TIME);
        assertEquals(Set.of(A4 + 1), soundingNotes());
    }

    @Test
    void noteSoundsUntilItIsReleased() {
        noteOn(A4);
        render(GLIDE_TIME);
        assertEquals(Set.of(A4), soundingNotes());
        assertTrue(peak(readLeft()) > 0.1);

        this.synthesizer.noteOff(A4);
        render(GLIDE_TIME);
        assertEquals(Set.of(), soundingNotes());
        assertEquals(0, peak(readLeft()));
    }

    @Test
    void repeatedNoteDoesNotCutOffTheOldOne() {
        noteOn(A4);
        render(GLIDE_TIME);
        this.synthesizer.noteOff(A4);
        render(0.005);
        noteOn(A4);
        render(0.015);
        assertEquals(2, partialCount());

        // At this volume a sine of 440 Hz moves by 0.0122 from one sample to the next, and two overlap
        final var left = readLeft();
        for (var index = 1; index < left.length; index++) {
            assertEquals(left[index - 1], left[index], 0.025, "frame " + index);
        }

        render(GLIDE_TIME);
        assertEquals(1, partialCount(), "the old note has not faded out");
    }

    @Test
    void repeatedNoteTakesItsOwnVoiceWhenAllSound() {
        for (var index = 0; index < Synthesizer.MAX_VOICES; index++) {
            noteOn(40 + index);
        }
        render(0.02);
        noteOn(50);
        render(0.02);

        assertEquals(notes(40, Synthesizer.MAX_VOICES), soundingNotes());
    }

    @Test
    void newNoteTakesTheQuietestVoiceWhenAllSound() {
        for (var index = 0; index < Synthesizer.MAX_VOICES; index++) {
            noteOn(40 + index);
        }
        render(0.02);

        // Released and therefore fading, so this is the voice to take
        this.synthesizer.noteOff(45);
        render(0.02);
        noteOn(90);
        render(0.02);

        final var expected = notes(40, Synthesizer.MAX_VOICES);
        expected.remove(45);
        expected.add(90);
        assertEquals(expected, soundingNotes());
    }

    @Test
    void newNoteTakesTheOldestVoiceWhenAllAreEquallyLoud() {
        for (var index = 0; index < Synthesizer.MAX_VOICES; index++) {
            noteOn(40 + index);
        }
        render(0.02);
        noteOn(90);
        render(0.02);

        final var expected = notes(41, Synthesizer.MAX_VOICES - 1);
        expected.add(90);
        assertEquals(expected, soundingNotes());
    }

    @Test
    void notesStartedTogetherDoNotSilenceEachOther() {
        for (var index = 0; index < Synthesizer.MAX_VOICES - 1; index++) {
            noteOn(40 + index);
        }
        render(0.02);

        // Both arrive in the same block, but only one voice is free
        noteOn(90);
        noteOn(91);
        render(0.02);

        assertTrue(soundingNotes().containsAll(Set.of(90, 91)), "sounding: " + soundingNotes());
    }

    @Test
    void risingNotesDoNotSilenceEachOther() {
        this.synthesizer.setInstrument(AdditiveInstrument.STRINGS);
        for (var index = 0; index < Synthesizer.MAX_VOICES - 1; index++) {
            noteOn(40 + index);
        }
        render(0.2);

        // Every note starts long before the one before it has risen to full scale
        for (var note = 90; note < 94; note++) {
            noteOn(note);
            render(0.01);
        }

        assertTrue(soundingNotes().containsAll(notes(90, 4)), "sounding: " + soundingNotes());
    }

    @Test
    void instrumentAppliesToNewNotesOnly() {
        noteOn(60);
        render(0.02);
        this.synthesizer.setInstrument(AdditiveInstrument.ORGAN);
        render(0.02);
        assertEquals(1, partialCount(), "the sounding sine has changed");

        noteOn(64);
        render(0.02);
        assertEquals(1 + AdditiveInstrument.ORGAN.getPartials().size(), partialCount());
    }

    @Test
    void volumeScalesTheSound() {
        this.synthesizer.setVolume(0.5);
        noteOn(A4);
        render(GLIDE_TIME);

        // Centered, so each channel gets its share of the constant power
        assertEquals(0.5 * Math.sqrt(0.5), peak(readLeft()), 0.005);
    }

    @Test
    void volumeGlidesToItsNewValue() {
        this.synthesizer.setVolume(0);
        noteOn(A4);
        render(GLIDE_TIME);
        this.synthesizer.setVolume(1);
        render((double) Synthesizer.BLOCK_FRAMES / Synthesizer.SAMPLE_RATE);

        // After 5 of the 20 ms the glide has covered about a quarter of the way
        final var peak = peak(readLeft());
        assertTrue(peak > 0 && peak < 0.3 * Math.sqrt(0.5), "peak " + peak);
    }

    @Test
    void volumeGlidesFromSampleToSample() {
        this.synthesizer.setVolume(0);
        noteOn(Pitch.LOWEST_NOTE);
        render(GLIDE_TIME);
        this.synthesizer.setVolume(1);
        render(0.02);

        // At full volume the lowest note moves by 0.0026 from one sample to the next, and the glide adds
        // at most 0.0008. A volume set once per block would jump by up to 0.17 at its edge.
        final var left = readLeft();
        for (var index = 1; index < left.length; index++) {
            assertEquals(left[index - 1], left[index], 0.005, "frame " + index);
        }
    }

    @Test
    void balanceGlidesFromSampleToSample() {
        this.synthesizer.setBalance(-1);
        noteOn(Pitch.LOWEST_NOTE);
        render(GLIDE_TIME);
        this.synthesizer.setBalance(1);
        render(0.015);

        // Read from before the change on, where the right channel would jump from silence to about 0.2
        final var right = new float[1000];
        this.synthesizer.getWaveform().read(new float[right.length], right);
        assertTrue(peak(right) > 0.05);
        for (var index = 1; index < right.length; index++) {
            assertEquals(right[index - 1], right[index], 0.005, "frame " + index);
        }
    }

    @Test
    void balanceMovesTheSoundToOneSide() {
        this.synthesizer.setBalance(-1);
        noteOn(A4);
        render(GLIDE_TIME);

        final var left = new float[1000];
        final var right = new float[1000];
        this.synthesizer.getWaveform().read(left, right);
        assertEquals(0.3, peak(left), 0.005);
        assertEquals(0, peak(right), 0.001);

        this.synthesizer.setBalance(1);
        render(GLIDE_TIME);

        this.synthesizer.getWaveform().read(left, right);
        assertEquals(0, peak(left), 0.001);
        assertEquals(0.3, peak(right), 0.005);
    }

    @Test
    void chordIsLimitedInsteadOfWrappingAround() {
        this.synthesizer.setVolume(1);
        for (var index = 0; index < Synthesizer.MAX_VOICES; index++) {
            noteOn(Pitch.LOWEST_NOTE + index);
        }
        render(GLIDE_TIME);

        final var block = new byte[Synthesizer.BLOCK_FRAMES * Synthesizer.BYTES_PER_FRAME];
        var largest = 0;
        var largestStep = 0;
        var previous = 0;
        for (var round = 0; round < 100; round++) {
            this.synthesizer.renderBlock(block);
            for (var index = 0; index < block.length; index += Synthesizer.BYTES_PER_FRAME) {
                final var sample = (short) (block[index] & 0xFF | block[index + 1] << 8);
                largest = Math.max(largest, Math.abs(sample));
                largestStep = Math.max(largestStep, Math.abs(sample - previous));
                previous = sample;
            }
        }

        assertEquals(Short.MAX_VALUE, largest);
        // A sample beyond the range would wrap to the other end of it, a step of nearly 65536
        assertTrue(largestStep <= Short.MAX_VALUE, "step " + largestStep);
        assertEquals(1, peak(readLeft()));
    }

    private void noteOn(final int note) {
        this.synthesizer.noteOn(note, Pitch.toFrequency(note, 440));
    }

    private void render(final double seconds) {
        SynthesizerRendering.render(this.synthesizer, seconds);
    }

    private static Set<Integer> notes(final int first, final int count) {
        final var notes = new HashSet<Integer>();
        for (var index = 0; index < count; index++) {
            notes.add(first + index);
        }
        return notes;
    }

    private Set<Integer> soundingNotes() {
        final var notes = new int[SpectrumSnapshot.getCapacity()];
        final var count = this.synthesizer.getSpectrum().read(notes, new double[notes.length],
                new double[notes.length]);
        final var sounding = new HashSet<Integer>();
        for (var index = 0; index < count; index++) {
            sounding.add(notes[index]);
        }
        return sounding;
    }

    private int partialCount() {
        final var capacity = SpectrumSnapshot.getCapacity();
        return this.synthesizer.getSpectrum().read(new int[capacity], new double[capacity], new double[capacity]);
    }

    /// Reads the newest 1000 frames of the left channel, about 21 ms.
    private float[] readLeft() {
        return readLeft(1000);
    }

    private float[] readLeft(final int frames) {
        final var left = new float[frames];
        this.synthesizer.getWaveform().read(left, new float[left.length]);
        return left;
    }

    private static double peak(final float[] samples) {
        var peak = 0d;
        for (final var sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        return peak;
    }

    /// An output line that plays nothing and records how it is used.
    private static final class FakeLine {

        private final List<String> calls = new CopyOnWriteArrayList<>();
        private final CountDownLatch sound = new CountDownLatch(1);
        private final CountDownLatch stopped = new CountDownLatch(1);
        private final boolean stuck;
        private volatile boolean failed;
        private volatile int writes;

        /// Creates a line.
        ///
        /// @param stuck whether writing blocks until the line is stopped
        private FakeLine(final boolean stuck) {
            this.stuck = stuck;
        }

        private SourceDataLine proxy() {
            return (SourceDataLine) Proxy.newProxyInstance(SourceDataLine.class.getClassLoader(),
                    new Class<?>[] {SourceDataLine.class}, (_, method, args) -> {
                        if ("write".equals(method.getName())) {
                            return write((byte[]) args[0]);
                        }
                        this.calls.add(method.getName());
                        if ("stop".equals(method.getName())) {
                            this.stopped.countDown();
                        }
                        return null;
                    });
        }

        private int write(final byte[] block) throws InterruptedException {
            if (this.stuck) {
                this.stopped.await();
                return 0;
            }
            this.writes = this.writes + 1;
            if (this.failed) {
                return 0;
            }
            for (var index = 1; index < block.length; index += 2) {
                // The high byte of a sample that is far from silence
                if (block[index] > 20) {
                    this.sound.countDown();
                }
            }
            return block.length;
        }

        private void awaitSound() {
            try {
                assertTrue(this.sound.await(10, TimeUnit.SECONDS), "nothing has been written");
            } catch (final InterruptedException ex) {
                throw new IllegalStateException(ex);
            }
        }

        private List<String> calls() {
            return List.copyOf(this.calls);
        }
    }
}
