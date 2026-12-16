package name.ulbricht.synthesizer.audio;

import java.util.concurrent.locks.LockSupport;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/// Plays the notes of the keyboard and writes them to the system audio output.
///
/// The sound is rendered in small blocks by a dedicated thread that blocks in
/// [SourceDataLine#write(byte[], int, int)], so the audio hardware determines the timing. The render
/// loop neither allocates memory nor acquires locks nor performs any I/O other than writing to the
/// line, because a stalled render loop is immediately audible as a dropout.
///
/// Notes, instrument, volume and balance can be changed at any time. Notes travel through the
/// [NoteQueue] and therefore have to come from a single thread, the remaining parameters through
/// volatile fields, which any thread may set. Volume and balance are
/// not applied instantly but approached with a short glide, so that a jumping parameter does not
/// produce an audible step.
public final class Synthesizer implements AutoCloseable {

    /// Samples per second and channel.
    public static final float SAMPLE_RATE = 48000f;

    /// Bits per sample.
    private static final int SAMPLE_SIZE_IN_BITS = 16;

    /// Number of channels, two for stereo.
    private static final int CHANNELS = 2;

    /// Bytes occupied by one frame, which holds one sample per channel.
    static final int BYTES_PER_FRAME = CHANNELS * SAMPLE_SIZE_IN_BITS / 8;

    /// Frames rendered per block. At 48 kHz this is about 5.3 ms of audio.
    static final int BLOCK_FRAMES = 256;

    /// Time in nanoseconds one block takes to play.
    private static final long BLOCK_TIME = (long) (BLOCK_FRAMES / SAMPLE_RATE * 1_000_000_000);

    /// Number of blocks the line buffers, which defines the output latency.
    private static final int LINE_BLOCKS = 4;

    /// Number of notes that can sound at the same time.
    public static final int MAX_VOICES = 16;

    /// Time in seconds a parameter needs to cover about 63 percent of the way to its target value.
    private static final double SMOOTHING_TIME = 0.020;

    /// Fraction of the remaining distance a parameter covers per frame.
    private static final double SMOOTHING_COEFFICIENT = 1 - Math.exp(-1 / (SMOOTHING_TIME * SAMPLE_RATE));

    /// Time in milliseconds the output is faded out before it is closed.
    ///
    /// Three times [#SMOOTHING_TIME], which leaves about five percent of the amplitude. Closing on a
    /// sounding note without this pause would cut the signal off and be heard as a click.
    private static final long FADE_OUT_TIME = 60;

    /// Time in milliseconds the render thread is given to end. It needs a few blocks at most, unless the
    /// audio device no longer takes any data.
    private static final long STOP_TIME = 1000;

    /// Largest amplitude of a signed 16 bit sample.
    private static final double SAMPLE_SCALE = Short.MAX_VALUE;

    /// The audio format used for the output line.
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, SAMPLE_SIZE_IN_BITS, CHANNELS, true, false);

    /// The voices available for playing notes. Allocated up front, so the render loop does not have to.
    private final Voice[] voices = new Voice[MAX_VOICES];

    private final NoteQueue noteQueue = new NoteQueue();

    private final WaveformBuffer waveform = new WaveformBuffer();
    private final SpectrumSnapshot spectrum = new SpectrumSnapshot();

    // Target values, written by the caller and read by the render thread
    private volatile Instrument targetInstrument = AdditiveInstrument.SINE;
    private volatile double targetBalance;
    private volatile double targetVolume = 0.3;

    // Current values, touched by the render thread only.
    // The volume starts at zero, so the first note fades in instead of starting with a click.
    private double currentBalance = this.targetBalance;
    private double currentVolume;

    /// Number of notes started so far. Touched by the render thread only.
    private long noteCounter;

    /// Whether the event read last still has to be applied. Touched by the render thread only.
    private boolean eventPending;

    private volatile boolean running;

    private SourceDataLine line;
    private Thread thread;

    /// Creates a new synthesizer with all its voices.
    public Synthesizer() {
        for (var index = 0; index < this.voices.length; index++) {
            this.voices[index] = new Voice();
        }
    }

    /// {@return the buffer holding the most recently rendered samples}
    public WaveformBuffer getWaveform() {
        return this.waveform;
    }

    /// {@return the partials that currently sound}
    public SpectrumSnapshot getSpectrum() {
        return this.spectrum;
    }

    /// Opens the audio output and starts rendering.
    ///
    /// @throws IllegalStateException if the audio output is not available
    public void start() {
        if (this.running) {
            return;
        }

        start(openLine(FORMAT));
    }

    /// Starts rendering to an open line.
    ///
    /// @param output the line, which is closed by [#close()]
    void start(final SourceDataLine output) {
        this.line = output;
        this.line.start();

        this.running = true;

        this.thread = new Thread(this::render, "audio");
        this.thread.setDaemon(true);
        this.thread.setPriority(Thread.MAX_PRIORITY);
        this.thread.start();
    }

    /// Opens an output line.
    ///
    /// @param format the audio format of the line
    /// @return the line, open but not started
    /// @throws IllegalStateException if there is no such line or it is in use
    static SourceDataLine openLine(final AudioFormat format) {
        try {
            final var line = AudioSystem.getSourceDataLine(format);
            line.open(format, LINE_BLOCKS * BLOCK_FRAMES * BYTES_PER_FRAME);
            return line;
        } catch (final LineUnavailableException | IllegalArgumentException ex) {
            // Without any matching audio device the line is not unavailable but an illegal argument
            throw new IllegalStateException("Audio output is not available", ex);
        }
    }

    /// Stops rendering and releases the audio output.
    @Override
    public void close() {
        if (!this.running) {
            return;
        }

        // Let the render thread fade the output out before it is asked to stop
        final var volume = this.targetVolume;
        this.targetVolume = 0;
        try {
            Thread.sleep(FADE_OUT_TIME);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }

        this.running = false;

        try {
            this.thread.join(STOP_TIME);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }

        // Let the buffered audio finish, otherwise closing cuts the sound off with a click. A device that
        // keeps the render thread from ending would never finish it; stopping the line ends that write.
        if (!this.thread.isAlive()) {
            this.line.drain();
        }
        this.line.stop();
        this.line.close();

        // For the next start
        this.targetVolume = volume;
    }

    /// Starts a note.
    ///
    /// @param midiNote the MIDI note number
    /// @param frequency the frequency in Hertz
    public void noteOn(final int midiNote, final double frequency) {
        this.noteQueue.write(midiNote, frequency, true);
    }

    /// Releases a note.
    ///
    /// @param midiNote the MIDI note number
    public void noteOff(final int midiNote) {
        this.noteQueue.write(midiNote, 0, false);
    }

    /// Sets the instrument the notes are played with.
    ///
    /// @param instrument the instrument
    public void setInstrument(final Instrument instrument) {
        this.targetInstrument = instrument;
    }

    /// Sets the stereo position the sound glides to.
    ///
    /// @param balance the position from -1 for fully left over 0 for centered to 1 for fully right
    public void setBalance(final double balance) {
        this.targetBalance = balance;
    }

    /// Sets the volume the sound glides to.
    ///
    /// @param volume the volume from 0 for silence to 1 for full scale
    public void setVolume(final double volume) {
        this.targetVolume = volume;
    }

    /// Renders block after block until [#close()] is called.
    ///
    /// Runs on the audio thread. Everything this loop needs is allocated up front.
    private void render() {
        final var block = new byte[BLOCK_FRAMES * BYTES_PER_FRAME];

        while (this.running) {
            renderBlock(block);
            final var written = this.line.write(block, 0, block.length);

            // A device that fails, because it was unplugged for instance, no longer sets the pace. The loop
            // keeps it on its own then, instead of occupying a processor.
            if (written < block.length && this.running) {
                LockSupport.parkNanos(BLOCK_TIME);
            }
        }
    }

    /// Renders one block of audio into the given buffer.
    ///
    /// The note events are applied once per block rather than per frame, because a delay of at most
    /// 5.3 ms is far below what a player can notice. Volume and balance in turn are interpolated per
    /// frame, otherwise a change would be a step every 256 samples and audible as a rasping artifact.
    ///
    /// @param block the buffer to fill
    void renderBlock(final byte[] block) {
        applyNoteEvents();

        var index = 0;

        for (var frame = 0; frame < BLOCK_FRAMES; frame++) {
            this.currentBalance += (this.targetBalance - this.currentBalance) * SMOOTHING_COEFFICIENT;
            this.currentVolume += (this.targetVolume - this.currentVolume) * SMOOTHING_COEFFICIENT;

            var sample = 0d;
            for (final var voice : this.voices) {
                sample += voice.render();
            }
            sample *= this.currentVolume;

            // Constant power panning, so that the loudness stays the same across the stereo field
            final var angle = (this.currentBalance + 1) / 2 * Math.PI / 2;

            // A chord sums several voices and can leave the range a sample can hold, so unlike a
            // single tone it has to be limited before it is scaled
            final var leftValue = Math.clamp(sample * Math.cos(angle), -1, 1);
            final var rightValue = Math.clamp(sample * Math.sin(angle), -1, 1);

            // Recorded after the limiter, so that the display shows what really leaves the synthesizer
            this.waveform.write((float) leftValue, (float) rightValue);

            final var left = (short) (leftValue * SAMPLE_SCALE);
            final var right = (short) (rightValue * SAMPLE_SCALE);

            block[index++] = (byte) left;
            block[index++] = (byte) (left >> 8);
            block[index++] = (byte) right;
            block[index++] = (byte) (right >> 8);
        }

        // One barrier per block makes the whole block visible to the display at once
        this.waveform.publish();
        publishSpectrum();
    }

    /// Hands the partials of all sounding voices over to the display.
    ///
    /// Runs once per block, so its 384 iterations at worst fall on 256 frames.
    private void publishSpectrum() {
        this.spectrum.begin();

        for (final var voice : this.voices) {
            for (var partial = 0; partial < voice.getPartialCount(); partial++) {
                // Without the master volume and the balance: the spectrum shows the timbre, and turning
                // the volume down should not scale the whole picture
                this.spectrum.add(voice.getNote(), voice.getPartialFrequency(partial),
                        voice.getPartialLevel(partial));
            }
        }

        this.spectrum.publish();
    }

    /// Applies all note events that have arrived since the last block.
    ///
    /// The instrument is read here rather than in the render loop, so that a note keeps the sound it
    /// was started with. That matches the concert pitch, which is also fixed when the note begins:
    /// retuning an instrument does not change a string that is already vibrating.
    ///
    /// A note that is started and released between two blocks would end before its first frame. Its
    /// release and everything behind it therefore wait for the next block, so that it is heard.
    private void applyNoteEvents() {
        final var firstNewNote = this.noteCounter;

        while (this.eventPending || this.noteQueue.read()) {
            this.eventPending = false;

            if (this.noteQueue.isNoteOn()) {
                // A note that is played again fades out on its old voice while the new one begins
                releaseVoices(this.noteQueue.getNote());
                findVoice(this.noteQueue.getNote()).start(this.noteQueue.getNote(), this.noteQueue.getFrequency(),
                        this.targetInstrument, this.noteCounter++);
            } else if (isStartedSince(this.noteQueue.getNote(), firstNewNote)) {
                this.eventPending = true;
                return;
            } else {
                releaseVoices(this.noteQueue.getNote());
            }
        }
    }

    /// Returns whether a note has been started recently.
    ///
    /// @param note the MIDI note number
    /// @param age  the age of the first voice that counts as recent
    /// @return `true` if a voice of that age or a later one plays the note
    private boolean isStartedSince(final int note, final long age) {
        for (final var voice : this.voices) {
            if (voice.getNote() == note && voice.getAge() >= age) {
                return true;
            }
        }
        return false;
    }

    /// Returns the voice a note is played on.
    ///
    /// A free voice is preferred. Only if all voices sound, one has to be taken away from its note, and
    /// that can be audible as a click, because it cuts off what the voice was playing. A voice already
    /// carrying the same note is taken first, since no other note is lost then. Otherwise the quietest
    /// voice is chosen so that the step is as small as it can be, and among equally loud ones the one
    /// sounding longest.
    ///
    /// @param note the MIDI note number
    /// @return the voice to play the note on
    private Voice findVoice(final int note) {
        Voice repeated = null;
        var quietest = this.voices[0];

        for (final var voice : this.voices) {
            if (voice.isFree()) {
                return voice;
            }
            if (voice.getNote() == note) {
                repeated = voice;
            }
            if (voice.getLoudness() < quietest.getLoudness()
                    || (voice.getLoudness() == quietest.getLoudness() && voice.getAge() < quietest.getAge())) {
                quietest = voice;
            }
        }

        return repeated != null ? repeated : quietest;
    }

    /// Lets every voice carrying the given note fade out.
    ///
    /// @param note the MIDI note number
    private void releaseVoices(final int note) {
        for (final var voice : this.voices) {
            if (voice.getNote() == note) {
                voice.release();
            }
        }
    }
}
