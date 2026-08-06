package name.ulbricht.synthesizer.audio;

/// Holds one period of a sine so that it can be looked up instead of computed.
///
/// Every instrument is built from sines, so this is the innermost operation of the whole synthesizer:
/// it runs once per partial, voice and frame. A lookup with linear interpolation costs about a
/// seventh of what [Math#sin(double)] costs, which is what leaves the render loop enough room for
/// rich instruments and all voices at once.
///
/// One table is enough for all of them. A sine carries no overtone that could exceed half the sample
/// rate, so unlike a table holding a whole waveform it needs no band limiting and no variant per
/// octave.
public final class SineTable {

    /// Number of samples one period is divided into. A power of two, so the index wraps with a mask.
    ///
    /// With linear interpolation between the samples the error stays below 1.2e-6, which is far below
    /// the 3e-5 a 16 bit sample can resolve. A larger table would be inaudible.
    private static final int SIZE = 2048;

    /// Mask that wraps an index into the table.
    private static final int MASK = SIZE - 1;

    /// Factor turning a phase in radians into a position in the table.
    private static final double POSITION_SCALE = SIZE / (2 * Math.PI);

    /// One period of a sine. One sample longer than the period, the last one repeating the first, so
    /// that the interpolation can always read the next sample without wrapping the index again.
    private static final double[] SAMPLES = new double[SIZE + 1];

    static {
        for (var index = 0; index <= SIZE; index++) {
            SAMPLES[index] = Math.sin(2 * Math.PI * index / SIZE);
        }
    }

    /// Prevents instantiation of this utility class.
    private SineTable() {
        // Nothing to do
    }

    /// Returns the value of a sine at the given phase.
    ///
    /// A phase beyond one period wraps, so a partial may be given its own multiple of the phase
    /// without reducing it first. Negative phases are not supported.
    ///
    /// @param phase the phase in radians, not negative
    /// @return the value from -1 to 1
    public static double sample(final double phase) {
        final var position = phase * POSITION_SCALE;
        final var slot = (int) position & MASK;
        final var fraction = position - (int) position;

        return SAMPLES[slot] + (SAMPLES[slot + 1] - SAMPLES[slot]) * fraction;
    }
}
