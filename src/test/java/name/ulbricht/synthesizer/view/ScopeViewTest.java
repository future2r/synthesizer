package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/// Tests the two functions the waveform picture depends on.
///
/// Both are pure, so they can be checked without a user interface — which is worth doing, because a
/// still picture depends entirely on them.
class ScopeViewTest {

    @Test
    void triggerFindsTheRisingZeroCrossingBetweenTwoSamples() {
        final var period = 100.0;
        final var crossing = 30.4;
        final var count = 2000;

        final var samples = new float[count];
        for (var index = 0; index < count; index++) {
            samples[index] = (float) Math.sin(2 * Math.PI * (index - crossing) / period);
        }

        // The crossing lies between two samples, so rounding to whole ones would be off by 0.4 samples,
        // which is nearly a pixel of tremble in every picture
        assertEquals(crossing, ScopeView.findTrigger(samples, samples, count, 500), 0.02);
    }

    @Test
    void triggerFallsBackToTheStartWithoutACrossing() {
        final var samples = new float[100];

        assertEquals(0, ScopeView.findTrigger(samples, samples, samples.length, 10));
    }

    @Test
    void triggerFallsBackToTheStartWithoutEnoughSamples() {
        final var samples = new float[10];

        assertEquals(0, ScopeView.findTrigger(samples, samples, 0, 500));
    }

    @Test
    void interpolationHitsTheSamplesExactly() {
        final var samples = new float[] { 0, 1, 0, -1, 0.5f, 0 };

        for (var index = 0; index < samples.length; index++) {
            assertEquals(samples[index], ScopeView.interpolate(samples, samples.length, index), 1e-6,
                    "position " + index);
        }
    }

    @Test
    void interpolationBeatsAStraightLineByOrdersOfMagnitude() {
        // Eleven samples per period is what the highest key of the keyboard produces at 48 kHz, so this
        // is the worst case the display has to draw
        final var period = 11.0;
        final var count = 64;

        final var samples = new float[count];
        for (var index = 0; index < count; index++) {
            samples[index] = (float) Math.sin(2 * Math.PI * index / period);
        }

        var cubicError = 0d;
        var linearError = 0d;

        for (var position = 2.0; position < count - 3; position += 0.05) {
            final var expected = Math.sin(2 * Math.PI * position / period);

            cubicError = Math.max(cubicError, Math.abs(ScopeView.interpolate(samples, count, position) - expected));
            linearError = Math.max(linearError, Math.abs(straightLine(samples, position) - expected));
        }

        assertTrue(cubicError < 0.005, "cubic error " + cubicError);
        assertTrue(cubicError < linearError / 10,
                "cubic error %f is not clearly better than linear %f".formatted(cubicError, linearError));
    }

    /// Reads the signal at a fractional position with a straight line between two samples.
    ///
    /// Only used to have something to compare the cubic interpolation against.
    ///
    /// @param samples  the samples
    /// @param position the position to read at
    /// @return the interpolated sample
    private static double straightLine(final float[] samples, final double position) {
        final var index = (int) Math.floor(position);
        final var fraction = position - index;

        return samples[index] + (samples[index + 1] - samples[index]) * fraction;
    }
}
