package name.ulbricht.synthesizer.audio;

/// Produces the sound of one note as the sum of its partials.
///
/// A voice is never created or discarded while the synthesizer runs. It is taken from a fixed pool,
/// plays a note and returns to the pool. Its arrays belong to the voice and are filled at note on,
/// never allocated, so that the render loop does not allocate either.
///
/// The amplitude is not switched on and off but ramped. Starting a note at full amplitude would place
/// a step into the signal, and a step is heard as a click regardless of how short the note is.
public final class Voice {

    /// Note number of a voice that is not in use.
    public static final int FREE = -1;

    /// Largest number of partials a voice can render.
    ///
    /// The richest instrument currently has 20. The few spare slots keep a somewhat richer one from
    /// requiring this number to be touched again. Partials beyond it are silently left out, which is
    /// why a test guards that no instrument exceeds it.
    public static final int MAX_PARTIALS = 24;

    /// Amplitude below which a sound is quieter than a 16 bit sample can represent.
    ///
    /// A partial that has fallen below this contributes nothing that could reach the output, so a note
    /// whose partials have all passed it is over, whether the key is still held or not.
    private static final double SILENCE = 1.0 / 32768;

    /// Factor turning a decay time into the fraction of amplitude lost per frame.
    ///
    /// A decay time is the time until a partial has fallen by 60 decibels, which is a factor of 1000.
    private static final double DECAY_EXPONENT = Math.log(1000);

    /// One full period of the phase.
    private static final double FULL_PERIOD = 2 * Math.PI;

    /// The stages the amplitude of a voice passes through.
    private enum Stage {

        /// The voice is silent and available.
        IDLE,

        /// The amplitude is rising after the note was started.
        ATTACK,

        /// The amplitude has reached full scale and stays there while the partials fade at their own pace.
        HELD,

        /// The amplitude is falling after the note was released.
        RELEASE
    }

    // One entry per partial of the note being played. Only the first partialCount entries are in use.
    private final double[] phases = new double[MAX_PARTIALS];
    private final double[] phaseIncrements = new double[MAX_PARTIALS];
    private final double[] levels = new double[MAX_PARTIALS];
    private final double[] decayCoefficients = new double[MAX_PARTIALS];
    private int partialCount;

    private int note = FREE;
    private double level;
    private double loudness;
    private double attackStep;
    private double releaseStep;
    private Stage stage = Stage.IDLE;
    private long age;

    /// Creates a silent voice that is not in use.
    public Voice() {
    }

    /// Starts a note on this voice.
    ///
    /// The amplitude rises from silence even if the voice still sounds, so that every note has the
    /// attack of its instrument.
    ///
    /// @param note       the MIDI note number
    /// @param frequency  the frequency of the fundamental in Hertz
    /// @param instrument the instrument that shapes the sound
    /// @param age        the number of notes started before this one
    public void start(final int note, final double frequency, final Instrument instrument, final long age) {
        this.note = note;
        this.age = age;

        final var envelope = instrument.getEnvelope();
        this.attackStep = 1 / (envelope.attackTime() * Synthesizer.SAMPLE_RATE);
        this.releaseStep = 1 / (envelope.releaseTime() * Synthesizer.SAMPLE_RATE);

        final var partials = instrument.getPartials();
        this.partialCount = 0;
        this.level = 0;
        this.loudness = 0;

        for (var index = 0; index < partials.size() && this.partialCount < MAX_PARTIALS; index++) {
            final var partial = partials.get(index);
            final var partialFrequency = frequency * partial.ratio();

            // A partial at or above half the sample rate cannot be represented. Rendering it anyway
            // would not produce a tone too high to hear but a wrong one, folded back down into the
            // audible range. Leaving it out is what keeps the upper octaves clean.
            if (partialFrequency >= Synthesizer.SAMPLE_RATE / 2) {
                continue;
            }

            this.phases[this.partialCount] = 0;
            this.phaseIncrements[this.partialCount] = FULL_PERIOD * partialFrequency / Synthesizer.SAMPLE_RATE;
            this.levels[this.partialCount] = partial.amplitude();
            this.decayCoefficients[this.partialCount] = toDecayCoefficient(partial.decayTime());

            this.loudness = Math.max(this.loudness, partial.amplitude());
            this.partialCount++;
        }

        this.stage = Stage.ATTACK;
    }

    /// Lets the note fade out.
    public void release() {
        if (this.stage != Stage.IDLE) {
            this.stage = Stage.RELEASE;
        }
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

    /// {@return the number of partials this voice currently sounds}
    ///
    /// Fewer than the instrument defines if some of them would have reached beyond half the sample rate.
    public int getPartialCount() {
        return this.partialCount;
    }

    /// Returns the frequency of one partial.
    ///
    /// Derived from the phase increment rather than kept in a field of its own, because that is the same
    /// value in a different unit.
    ///
    /// @param partial the number of the partial, from 0 to [#getPartialCount()]
    /// @return the frequency in Hertz
    public double getPartialFrequency(final int partial) {
        return this.phaseIncrements[partial] * Synthesizer.SAMPLE_RATE / FULL_PERIOD;
    }

    /// Returns the amplitude of one partial including the amplitude of the note it belongs to.
    ///
    /// @param partial the number of the partial, from 0 to [#getPartialCount()]
    /// @return the amplitude from 0 to 1
    public double getPartialLevel(final int partial) {
        return this.levels[partial] * this.level;
    }

    /// {@return how loud this voice currently is, from 0 for silence to 1 for full scale}
    ///
    /// Used to decide which voice to take away when a note has to be played and none is free. The
    /// stage alone would not tell: a piano note that has almost died is still being held.
    ///
    /// A note that is still rising counts as loud as it is about to become. Otherwise the note started
    /// last would be the quietest one, and the next note would take its voice away before it was heard.
    public double getLoudness() {
        return this.loudness;
    }

    /// Renders the next sample and advances the voice by one frame.
    ///
    /// Runs on the audio thread for every frame and for every voice, whether it sounds or not.
    ///
    /// @return the sample value from -1 to 1
    public double render() {
        advanceLevel();
        if (this.stage == Stage.IDLE) {
            return 0;
        }

        var value = 0d;
        var loudestPartial = 0d;

        for (var partial = 0; partial < this.partialCount; partial++) {
            value += SineTable.sample(this.phases[partial]) * this.levels[partial];

            this.levels[partial] -= this.levels[partial] * this.decayCoefficients[partial];
            loudestPartial = Math.max(loudestPartial, this.levels[partial]);

            this.phases[partial] += this.phaseIncrements[partial];
            if (this.phases[partial] >= FULL_PERIOD) {
                this.phases[partial] -= FULL_PERIOD;
            }
        }

        final var sample = value * this.level;
        this.loudness = this.stage == Stage.ATTACK ? loudestPartial : loudestPartial * this.level;

        // A note whose partials have all died gives its voice back even while the key is still held.
        // Without this a held piano chord would occupy every voice long after it fell silent.
        if (loudestPartial < SILENCE) {
            free();
        }

        return sample;
    }

    /// Advances the amplitude of the note by one frame. A note that has faded out frees the voice.
    private void advanceLevel() {
        switch (this.stage) {
            case ATTACK -> {
                this.level += this.attackStep;
                if (this.level >= 1) {
                    this.level = 1;
                    this.stage = Stage.HELD;
                }
            }
            case RELEASE -> {
                this.level -= this.releaseStep;
                if (this.level <= 0) {
                    free();
                }
            }
            case IDLE, HELD -> {
                // The amplitude of the note stays where it is, the partials of a held one fade on their own
            }
            default -> throw new IllegalStateException("Unknown stage: " + this.stage);
        }
    }

    /// Returns the voice to the pool.
    private void free() {
        this.note = FREE;
        this.stage = Stage.IDLE;
        this.level = 0;
        this.loudness = 0;
        this.partialCount = 0;
    }

    /// Returns the fraction of amplitude a partial loses per frame.
    ///
    /// @param decayTime the time in seconds until the partial has fallen by 60 decibels, or 0 if it
    ///                  does not fade
    /// @return the fraction per frame, 0 if the partial does not fade
    private static double toDecayCoefficient(final double decayTime) {
        if (decayTime <= 0) {
            return 0;
        }

        return 1 - Math.exp(-DECAY_EXPONENT / (decayTime * Synthesizer.SAMPLE_RATE));
    }
}
