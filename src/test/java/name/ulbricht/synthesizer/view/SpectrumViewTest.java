package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/// Tests the two scales of the spectrum picture.
class SpectrumViewTest {

    private static final double WIDTH = 900;
    private static final double HEIGHT = 600;

    @Test
    void frequencyScaleSpansTheWholeWidth() {
        assertEquals(0, SpectrumView.toX(20, WIDTH), 1e-9);
        assertEquals(WIDTH, SpectrumView.toX(20000, WIDTH), 1e-9);
    }

    @Test
    void frequencyScaleGivesEveryDecadeTheSameSpace() {
        // 20 Hz to 20 kHz are three decades
        assertEquals(WIDTH / 3, SpectrumView.toX(200, WIDTH), 1e-6);
        assertEquals(2 * WIDTH / 3, SpectrumView.toX(2000, WIDTH), 1e-6);
    }

    @Test
    void frequencyScaleGivesEveryOctaveTheSameSpace() {
        final var lower = SpectrumView.toX(880, WIDTH) - SpectrumView.toX(440, WIDTH);
        final var upper = SpectrumView.toX(3520, WIDTH) - SpectrumView.toX(1760, WIDTH);

        // This is the point of the logarithmic scale: a linear one would push the lowest five octaves of
        // the keyboard into the leftmost tenth of the width
        assertEquals(lower, upper, 1e-6);
    }

    @Test
    void levelScaleIsInDecibels() {
        assertEquals(0, SpectrumView.toY(1, HEIGHT), 1e-9);

        // -60 dB is a factor of 1000 and sits on the bottom edge
        assertEquals(HEIGHT, SpectrumView.toY(0.001, HEIGHT), 1e-6);

        // -30 dB is a factor of about 31.6 and sits exactly halfway
        assertEquals(HEIGHT / 2, SpectrumView.toY(Math.pow(10, -1.5), HEIGHT), 1e-6);
    }

    @Test
    void everythingBelowTheFloorRestsOnIt() {
        assertEquals(HEIGHT, SpectrumView.toY(0, HEIGHT), 1e-9);
        assertEquals(HEIGHT, SpectrumView.toY(1e-9, HEIGHT), 1e-9);
    }
}
