package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javafx.scene.image.Image;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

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

    @Test
    void everyLevelLineHasALabel() throws Exception {
        final var image = HeadlessToolkit.call(() -> {
            final var view = new SpectrumView();
            view.resize(WIDTH, HEIGHT);
            view.layout();
            return view.snapshot(null, null);
        });

        // The scale covers 60 decibels with a line every 12, the topmost one along the upper edge
        for (var line = 0; line < 5; line++) {
            final var top = (int) (line * HEIGHT / 5) + 2;
            assertTrue(hasMarks(image, top, top + 16), "no label below line " + line);
        }
    }

    @Test
    void partialsCarryTheColorOfTheirPitchClass() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        viewModel.noteOn(60);
        viewModel.noteOn(64);
        viewModel.noteOn(72);
        SynthesizerRendering.render(synthesizer, 0.1);

        final var image = draw(viewModel);
        final var c4 = hueAt(image, 261.63);
        assertEquals(c4, hueAt(image, 523.25), 2, "C4 and C5");
        assertTrue(Math.abs(c4 - hueAt(image, 329.63)) > 30, "C4 and E4");
    }

    @Test
    void partialHasSharpEdges() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        viewModel.noteOn(69);
        SynthesizerRendering.render(synthesizer, 0.1);

        final var reader = draw(viewModel).getPixelReader();
        final var x = (int) SpectrumView.toX(440, WIDTH);
        var colored = 0;
        for (var column = x - 3; column <= x + 3; column++) {
            if (reader.getColor(column, (int) HEIGHT / 2).getSaturation() > 0.1) {
                colored++;
            }
        }
        assertEquals(2, colored);
    }

    @Test
    void hintIsShownWhileThereIsNothingToSee() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        viewModel.setInstrument(AdditiveInstrument.CHURCH_BELL);
        assertTrue(hasHint(draw(viewModel)), "nothing has been played");

        viewModel.noteOn(60);
        SynthesizerRendering.render(synthesizer, 1);
        assertFalse(hasHint(draw(viewModel)), "the bell sounds");

        // Still held and rendered, but below the 60 decibels the picture covers
        SynthesizerRendering.render(synthesizer, 9);
        assertTrue(viewModel.readSpectrum(new int[1], new double[1], new double[1]) > 0);
        assertTrue(hasHint(draw(viewModel)), "the bell has faded");
    }

    private static Image draw(final MainViewModel viewModel) throws Exception {
        return HeadlessToolkit.call(() -> {
            final var view = new SpectrumView();
            view.setViewModel(viewModel);
            view.resize(WIDTH, HEIGHT);
            view.layout();
            return view.snapshot(null, null);
        });
    }

    /// Returns whether there is gray text in the middle, where no grid line runs.
    private static boolean hasHint(final Image image) {
        for (var y = (int) HEIGHT / 2 - 12; y < HEIGHT / 2 + 4; y++) {
            for (var x = (int) WIDTH / 2 - 30; x < WIDTH / 2 + 30; x++) {
                final var color = image.getPixelReader().getColor(x, y);
                if (color.getBrightness() < 0.8 && color.getSaturation() < 0.1) {
                    return true;
                }
            }
        }
        return false;
    }

    /// Returns the hue of the line drawn at a frequency.
    private static double hueAt(final Image image, final double frequency) {
        final var color = image.getPixelReader().getColor((int) SpectrumView.toX(frequency, WIDTH),
                (int) HEIGHT / 2);
        assertTrue(color.getSaturation() > 0.3, "no line at " + frequency + " Hz");
        return color.getHue();
    }

    /// Returns whether anything is drawn at the left edge between two rows.
    private static boolean hasMarks(final Image image, final int fromY, final int toY) {
        final var background = image.getPixelReader().getArgb(0, fromY);
        for (var y = fromY; y < toY; y++) {
            for (var x = 0; x < 40; x++) {
                if (image.getPixelReader().getArgb(x, y) != background) {
                    return true;
                }
            }
        }
        return false;
    }
}
