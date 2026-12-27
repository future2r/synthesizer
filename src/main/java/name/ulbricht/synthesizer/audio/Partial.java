package name.ulbricht.synthesizer.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/// One sine an instrument is built from, given relative to the fundamental of the note.
///
/// A ratio of 2 is the octave above the fundamental. The ratios do not have to be whole numbers: the
/// partials of a struck bar or of a bell are no multiple of its fundamental, and it is exactly that
/// which makes them sound like metal rather than like a string.
///
/// The decay time is what turns a sum of sines into an instrument. A static mixture always sounds
/// like an organ, however many partials it has, because the ear recognizes an instrument by the way
/// its spectrum changes: the upper partials of a piano are gone within a fraction of a second while
/// its fundamental still rings for seconds.
///
/// @param ratio     the frequency of this partial as a multiple of the fundamental
/// @param amplitude the amplitude of this partial relative to the other partials
/// @param decayTime the time in seconds until this partial has fallen by 60 decibels, or 0 if it does
///                  not fade at all
public record Partial(double ratio, double amplitude, double decayTime) {

    /// Number of periods of the fundamental the search for the loudest moment covers.
    ///
    /// One period would do if every ratio were a whole number. They are not: the partials of a bell
    /// drift apart and meet again only after many periods, and it is that meeting which is the
    /// loudest moment.
    private static final int PEAK_PERIODS = 16;

    /// Number of points per period the search for the loudest moment evaluates.
    private static final int PEAK_STEPS_PER_PERIOD = 512;

    /// Checks the values of a partial.
    public Partial {
        if (!(ratio > 0)) {
            throw new IllegalArgumentException("The ratio has to be positive: " + ratio);
        }
        if (!(amplitude >= 0)) {
            throw new IllegalArgumentException("The amplitude cannot be negative: " + amplitude);
        }
        if (!(decayTime >= 0)) {
            throw new IllegalArgumentException("The decay time cannot be negative: " + decayTime);
        }
    }

    /// Creates a partial that does not fade.
    ///
    /// @param ratio     the frequency of this partial as a multiple of the fundamental
    /// @param amplitude the amplitude of this partial relative to the other partials
    public Partial(final double ratio, final double amplitude) {
        this(ratio, amplitude, 0);
    }

    /// Builds partials whose values follow from the number of the partial.
    ///
    /// The number runs from 1 to the given count, so a harmonic series is `number -> number`.
    ///
    /// @param count     the number of partials to build
    /// @param ratio     returns the ratio of a partial
    /// @param amplitude returns the amplitude of a partial
    /// @param decayTime returns the decay time of a partial in seconds
    /// @return the partials
    public static List<Partial> series(final int count, final IntToDoubleFunction ratio,
            final IntToDoubleFunction amplitude, final IntToDoubleFunction decayTime) {
        final var partials = new ArrayList<Partial>(count);

        for (var number = 1; number <= count; number++) {
            partials.add(new Partial(ratio.applyAsDouble(number), amplitude.applyAsDouble(number),
                    decayTime.applyAsDouble(number)));
        }

        return List.copyOf(partials);
    }

    /// Builds partials from explicit values.
    ///
    /// @param ratios     the ratio of every partial
    /// @param amplitudes the amplitude of every partial
    /// @param decayTimes the decay time of every partial in seconds
    /// @return the partials
    /// @throws IllegalArgumentException if the arrays differ in length
    public static List<Partial> values(final double[] ratios, final double[] amplitudes, final double[] decayTimes) {
        if (ratios.length != amplitudes.length || ratios.length != decayTimes.length) {
            throw new IllegalArgumentException("Every partial needs a ratio, an amplitude and a decay time");
        }

        final var partials = new ArrayList<Partial>(ratios.length);

        for (var index = 0; index < ratios.length; index++) {
            partials.add(new Partial(ratios[index], amplitudes[index], decayTimes[index]));
        }

        return List.copyOf(partials);
    }

    /// Builds partials from explicit values that do not fade.
    ///
    /// @param ratios     the ratio of every partial
    /// @param amplitudes the amplitude of every partial
    /// @return the partials
    /// @throws IllegalArgumentException if the arrays differ in length
    public static List<Partial> values(final double[] ratios, final double[] amplitudes) {
        return values(ratios, amplitudes, new double[ratios.length]);
    }

    /// Scales the amplitudes so that the loudest moment of the sound would reach full scale if no partial
    /// faded.
    ///
    /// Scaling by the sum of the amplitudes instead would guarantee the same without any search, but
    /// it would make a rich instrument audibly quieter than a plain sine, because the partials never
    /// reach their maximum at the same moment. Selecting another instrument would then change the
    /// volume, which is why the loudest moment is measured rather than bounded.
    ///
    /// The decay times are left out, because their effect depends on the note: the lower it is, the more of
    /// the upper partials has gone before they meet. Instruments whose partials fade fast therefore stay
    /// below full scale, most of all on low notes.
    ///
    /// The search covers a limited stretch of time, so partials with ratios that never quite meet can
    /// still exceed full scale later. That case is covered by the limiter in [Synthesizer], which a
    /// chord needs anyway.
    ///
    /// @param partials the partials to scale
    /// @return the scaled partials
    public static List<Partial> normalized(final List<Partial> partials) {
        final var peak = findPeak(partials);
        if (peak <= 0) {
            return partials;
        }

        return partials.stream()
                .map(partial -> new Partial(partial.ratio(), partial.amplitude() / peak, partial.decayTime()))
                .toList();
    }

    /// Returns the amplitude of the loudest moment of partials that do not fade.
    ///
    /// @param partials the partials
    /// @return the amplitude, 0 if the partials are silent
    private static double findPeak(final List<Partial> partials) {
        var peak = 0d;

        for (var step = 0; step < PEAK_PERIODS * PEAK_STEPS_PER_PERIOD; step++) {
            final var phase = 2 * Math.PI * step / PEAK_STEPS_PER_PERIOD;

            var value = 0d;
            for (final var partial : partials) {
                value += SineTable.sample(partial.ratio() * phase) * partial.amplitude();
            }

            peak = Math.max(peak, Math.abs(value));
        }

        return peak;
    }
}
