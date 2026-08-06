package name.ulbricht.synthesizer.audio;

/// Produces the sound of one note.
///
/// A voice is never created or discarded while the synthesizer runs. It is taken from a fixed pool,
/// plays a note and returns to the pool, so that the render loop does not allocate.
///
/// The amplitude is not switched on and off but ramped. Starting a note at full amplitude would place
/// a step into the signal, and a step is heard as a click regardless of how short the note is.
public final class Voice {

    /// Note number of a voice that is not in use.
    public static final int FREE = -1;

    /// Time in seconds the amplitude needs to rise to full scale.
    private static final double ATTACK_TIME = 0.005;

    /// Time in seconds the amplitude needs to fall back to silence.
    private static final double RELEASE_TIME = 0.060;

    /// Amplitude the voice gains per frame while the note starts.
    private static final double ATTACK_STEP = 1 / (ATTACK_TIME * Synthesizer.SAMPLE_RATE);

    /// Amplitude the voice loses per frame while the note fades out.
    private static final double RELEASE_STEP = 1 / (RELEASE_TIME * Synthesizer.SAMPLE_RATE);

    /// The stages the amplitude of a voice passes through.
    private enum Stage {

        /// The voice is silent and available.
        IDLE,

        /// The amplitude is rising after the note was started.
        ATTACK,

        /// The amplitude has reached full scale and stays there.
        SUSTAIN,

        /// The amplitude is falling after the note was released.
        RELEASE
    }

    private int note = FREE;
    private double phaseIncrement;
    private double phase;
    private double level;
    private Stage stage = Stage.IDLE;
    private long age;

    /// Starts a note on this voice.
    ///
    /// The phase is deliberately not reset. A voice that is taken away from a sounding note still
    /// carries an amplitude, and jumping back to the start of the period would be a step in the
    /// signal. Continuing the phase keeps the signal itself continuous.
    ///
    /// @param note      the MIDI note number
    /// @param frequency the frequency in Hertz
    /// @param age       the number of notes started before this one
    public void start(final int note, final double frequency, final long age) {
        this.note = note;
        this.phaseIncrement = 2 * Math.PI * frequency / Synthesizer.SAMPLE_RATE;
        this.age = age;
        this.stage = Stage.ATTACK;
    }

    /// Lets the note fade out.
    public void release() {
        if (this.stage != Stage.IDLE)
            this.stage = Stage.RELEASE;
    }

    /// {@return the MIDI note number of the note this voice plays, or [#FREE]}
    public int getNote() {
        return this.note;
    }

    /// {@return whether this voice is available for a new note}
    public boolean isFree() {
        return this.stage == Stage.IDLE;
    }

    /// {@return the number of notes that had been started when this voice took its note}
    ///
    /// The lower the value, the longer the voice has been in use.
    public long getAge() {
        return this.age;
    }

    /// Renders the next sample and advances the voice by one frame.
    ///
    /// Runs on the audio thread for every frame and for every voice, whether it sounds or not.
    ///
    /// @param instrument the instrument that shapes the wave
    /// @return the sample value from -1 to 1
    public double render(final Instrument instrument) {
        switch (this.stage) {
            case IDLE -> {
                return 0;
            }
            case ATTACK -> {
                this.level += ATTACK_STEP;
                if (this.level >= 1) {
                    this.level = 1;
                    this.stage = Stage.SUSTAIN;
                }
            }
            case SUSTAIN -> {
                // The amplitude stays where it is
            }
            case RELEASE -> {
                this.level -= RELEASE_STEP;
                if (this.level <= 0) {
                    this.level = 0;
                    this.stage = Stage.IDLE;
                    this.note = FREE;
                    return 0;
                }
            }
        }

        final var value = instrument.sample(this.phase) * this.level;

        this.phase += this.phaseIncrement;
        if (this.phase >= 2 * Math.PI)
            this.phase -= 2 * Math.PI;

        return value;
    }
}
