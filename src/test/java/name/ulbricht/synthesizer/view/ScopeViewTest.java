package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javafx.scene.image.Image;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

/// Tests the waveform picture and the two functions that keep it still.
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
    void triggerKeepsItsPlaceInAWaveThatCrossesZeroSeveralTimes() {
        // An organ: between its whole periods the sum of the partials rises through zero once more
        final var period = 218.2;
        final var partials = AdditiveInstrument.ORGAN.getPartials();
        final var count = 2812;

        for (var start = 0; start < period; start += 7) {
            final var samples = new float[count];
            for (var index = 0; index < count; index++) {
                for (final var partial : partials) {
                    samples[index] += (float) (partial.amplitude()
                            * Math.sin(2 * Math.PI * partial.ratio() * (start + index) / period));
                }
            }

            final var periods = (start + ScopeView.findTrigger(samples, samples, count, 960)) / period;
            assertEquals(Math.rint(periods), periods, 0.002, "start " + start);
        }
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

    @Test
    void everyChannelHasItsOwnCurve() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        viewModel.setVolume(0.8);
        viewModel.setBalance(-1);
        viewModel.noteOn(69);
        SynthesizerRendering.render(synthesizer, 0.3);

        final var image = HeadlessToolkit.call(() -> {
            final var view = new ScopeView();
            view.setViewModel(viewModel);
            view.resize(600, 408);
            view.layout();
            return view.snapshot(null, null);
        });

        // Two areas of 200 pixels with a gap of 8. The left channel reaches 80 percent of its area in both
        // directions, the right one is silent.
        assertEquals(160, curveHeight(image, 0, 200), 4);
        assertTrue(curveHeight(image, 208, 408) <= 2);
    }

    @Test
    void waveStandsStill() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        viewModel.setVolume(0.8);
        viewModel.noteOn(69);
        SynthesizerRendering.render(synthesizer, 0.3);
        final var view = HeadlessToolkit.call(ScopeView::new);
        view.setViewModel(viewModel);
        view.resize(600, 408);

        final var first = curveTops(view);
        for (var picture = 0; picture < 5; picture++) {
            // One block is no multiple of a period, so the samples begin at another point of the wave
            SynthesizerRendering.render(synthesizer, 0.005);
            final var next = curveTops(view);
            for (var x = 0; x < first.length; x++) {
                assertEquals(first[x], next[x], 2, "column " + x);
            }
        }
    }

    /// Draws a view and returns the highest colored row of every column in the area of the left channel.
    private static int[] curveTops(final ScopeView view) throws Exception {
        final var image = HeadlessToolkit.call(() -> {
            view.layout();
            view.refresh();
            return view.snapshot(null, null);
        });
        final var tops = new int[(int) image.getWidth()];
        for (var x = 0; x < tops.length; x++) {
            while (tops[x] < 200 && image.getPixelReader().getColor(x, tops[x]).getSaturation() <= 0.3) {
                tops[x]++;
            }
        }
        return tops;
    }

    /// Returns the number of rows between the highest and the lowest colored pixel of an area.
    private static int curveHeight(final Image image, final int fromY, final int toY) {
        var top = toY;
        var bottom = fromY;
        for (var y = fromY; y < toY; y++) {
            for (var x = 0; x < image.getWidth(); x++) {
                if (image.getPixelReader().getColor(x, y).getSaturation() > 0.3) {
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return Math.max(bottom - top, 0);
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
