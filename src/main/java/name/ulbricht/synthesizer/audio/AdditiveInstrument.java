package name.ulbricht.synthesizer.audio;

import java.util.List;

/// The instruments built from a set of sines.
///
/// Adding an instrument means adding one constant. The values are starting points to be tuned by ear
/// rather than measurements, but the shape of each one is not arbitrary: whether the partials keep
/// their level or fade at their own pace decides whether something sounds like a pipe or like a
/// string, and whether their ratios are whole numbers decides whether it sounds like a string or like
/// metal.
public enum AdditiveInstrument implements Instrument {

    /// A single sine, the sound of one frequency without any overtone.
    SINE("instrument.sine",
            List.of(new Partial(1, 1)),
            new Envelope(0.005, 0.060)),

    /// Drawbars of an organ: a fixed mixture of harmonics that does not change while the key is held.
    ORGAN("instrument.organ",
            Partial.values(
                    new double[] { 1, 2, 3, 4, 6, 8 },
                    new double[] { 1, 0.7, 0.5, 0.35, 0.25, 0.2 }),
            new Envelope(0.010, 0.080)),

    /// Almost a sine with a slow onset, which is what makes a flute sound breathy rather than plucked.
    FLUTE("instrument.flute",
            Partial.values(
                    new double[] { 1, 2, 3 },
                    new double[] { 1, 0.25, 0.08 }),
            new Envelope(0.060, 0.120)),

    /// A pipe closed at one end carries the odd harmonics only, which gives the hollow tone.
    CLARINET("instrument.clarinet",
            Partial.values(
                    new double[] { 1, 3, 5, 7 },
                    new double[] { 1, 0.6, 0.3, 0.15 }),
            new Envelope(0.030, 0.090)),

    /// A bowed string: the full harmonic series, held as long as the bow moves.
    STRINGS("instrument.strings",
            Partial.series(12, number -> number, number -> 1.0 / number, _ -> 0),
            new Envelope(0.080, 0.200)),

    /// A plucked string: the same series, but every partial fades and the upper ones fade first.
    PLUCKED_STRING("instrument.pluckedString",
            Partial.series(16, number -> number, number -> 1.0 / number, number -> 1.5 / number),
            new Envelope(0.003, 0.150)),

    /// Brighter and shorter than a plucked string, because the plectrum excites the upper partials more.
    HARPSICHORD("instrument.harpsichord",
            Partial.series(20, number -> number, number -> 1 / Math.sqrt(number), number -> 0.8 / number),
            new Envelope(0.002, 0.100)),

    /// A struck string: the fundamental rings for seconds while the upper partials are gone at once.
    PIANO("instrument.piano",
            Partial.series(16, AdditiveInstrument::pianoRatio, number -> Math.pow(number, -1.2),
                    number -> 5 / Math.pow(number, 1.5)),
            new Envelope(0.003, 0.300)),

    /// A struck bar. Its partials are no multiple of the fundamental, which is what makes it metal.
    GLOCKENSPIEL("instrument.glockenspiel",
            Partial.values(
                    new double[] { 1, 2.76, 5.40, 8.93 },
                    new double[] { 1, 0.5, 0.25, 0.12 },
                    new double[] { 3, 2, 1.5, 1 }),
            new Envelope(0.002, 0.200)),

    /// The same bar, much longer. A tube rings for the better part of ten seconds.
    TUBULAR_BELL("instrument.tubularBell",
            Partial.values(
                    new double[] { 1, 2.76, 5.40, 8.93 },
                    new double[] { 1, 0.5, 0.25, 0.12 },
                    new double[] { 8, 5, 3, 2 }),
            new Envelope(0.003, 0.400)),

    /// A cast bell. The partial at 1.2 is a minor third above the fundamental and is the reason a
    /// bell sounds minor although nobody played a chord.
    CHURCH_BELL("instrument.churchBell",
            Partial.values(
                    new double[] { 0.5, 1, 1.2, 1.5, 2, 2.5 },
                    new double[] { 0.6, 1, 0.7, 0.5, 0.4, 0.25 },
                    new double[] { 10, 9, 8, 7, 6, 5 }),
            new Envelope(0.005, 0.500)),

    /// A wooden bar, tuned by undercutting so that its partials land near 1, 4 and 10. Dry and short.
    MARIMBA("instrument.marimba",
            Partial.values(
                    new double[] { 1, 4, 10 },
                    new double[] { 1, 0.3, 0.1 },
                    new double[] { 0.6, 0.3, 0.15 }),
            new Envelope(0.002, 0.080)),

    /// The same ratios in metal with a resonator underneath, which makes it ring far longer.
    VIBRAPHONE("instrument.vibraphone",
            Partial.values(
                    new double[] { 1, 4, 10 },
                    new double[] { 1, 0.25, 0.08 },
                    new double[] { 2.5, 1.2, 0.6 }),
            new Envelope(0.002, 0.150)),

    /// The vibration modes of a circular membrane, which lie close together and low.
    TIMPANI("instrument.timpani",
            Partial.values(
                    new double[] { 1, 1.59, 2.14, 2.30, 2.65, 2.92 },
                    new double[] { 1, 0.5, 0.35, 0.3, 0.2, 0.15 },
                    new double[] { 1.2, 1.0, 0.9, 0.8, 0.7, 0.6 }),
            new Envelope(0.002, 0.100));

    private final String key;
    private final List<Partial> partials;
    private final Envelope envelope;

    /// Creates an instrument.
    ///
    /// @param key      the key of the display name in the resource bundle
    /// @param partials the sines the instrument is built from
    /// @param envelope the course the amplitude of a note takes
    AdditiveInstrument(final String key, final List<Partial> partials, final Envelope envelope) {
        this.key = key;
        this.partials = Partial.normalized(partials);
        this.envelope = envelope;
    }

    @Override
    public String getKey() {
        return this.key;
    }

    @Override
    public List<Partial> getPartials() {
        return this.partials;
    }

    @Override
    public Envelope getEnvelope() {
        return this.envelope;
    }

    /// Returns the ratio of a partial of a piano string.
    ///
    /// A real string is stiff, so its partials lie slightly above the whole multiples of its
    /// fundamental. Without that stretch an additive piano sounds noticeably sterile.
    ///
    /// A method rather than a constant, because an enum constant may not read a field of its own enum
    /// while the constants are still being created.
    ///
    /// @param number the number of the partial, starting at 1
    /// @return the ratio to the fundamental
    private static double pianoRatio(final int number) {
        final var inharmonicity = 0.0004;
        return number * Math.sqrt(1 + inharmonicity * number * number);
    }
}
