package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

/// Tests the two scales of the spectrum picture.
class SpectrumViewTest {

    private static final double WIDTH = 900;
    private static final double HEIGHT = 600;

    /// Left edge of the grid.
    private static final int GRID_X = 24;

    @Test
    void frequencyScaleSpansTheWholeWidth() {
        assertEquals(0, SpectrumView.toX(15.625, WIDTH), 1e-9);
        assertEquals(WIDTH, SpectrumView.toX(16000, WIDTH), 1e-9);
    }

    @Test
    void frequencyScaleGivesEveryOctaveAColumn() {
        final var lower = SpectrumView.toX(880, WIDTH) - SpectrumView.toX(440, WIDTH);
        final var upper = SpectrumView.toX(3520, WIDTH) - SpectrumView.toX(1760, WIDTH);

        // This is the point of the logarithmic scale: a linear one would push the lowest five octaves of
        // the keyboard into the leftmost tenth of the width
        assertEquals(WIDTH / CanvasView.COLUMNS, lower, 1e-6);
        assertEquals(WIDTH / CanvasView.COLUMNS, upper, 1e-6);
    }

    @Test
    void levelScaleIsInDecibels() {
        assertEquals(0, SpectrumView.toY(1, HEIGHT), 1e-9);

        // -48 dB sits on the bottom edge
        assertEquals(HEIGHT, SpectrumView.toY(Math.pow(10, -2.4), HEIGHT), 1e-6);

        // -24 dB sits exactly halfway
        assertEquals(HEIGHT / 2, SpectrumView.toY(Math.pow(10, -1.2), HEIGHT), 1e-6);
    }

    @Test
    void everythingBelowTheFloorRestsOnIt() {
        assertEquals(HEIGHT, SpectrumView.toY(0, HEIGHT), 1e-9);
        assertEquals(HEIGHT, SpectrumView.toY(1e-9, HEIGHT), 1e-9);
    }

    @Test
    void labelsStandBesideTheGrid() throws Exception {
        final var image = HeadlessToolkit.call(() -> {
            final var view = new SpectrumView();
            view.resize(WIDTH, HEIGHT);
            view.layout();
            return snapshot(view);
        });

        // One label every other row: the unit at the top, then -12, -24 and -36
        for (var label = 0; label < 4; label++) {
            final var middle = (int) (2 + label * (HEIGHT - 18) / 4);
            assertTrue(hasMarks(image, 0, GRID_X - 3, Math.max(middle - 6, 0), middle + 12), "label " + label);
        }
        assertFalse(hasMarks(image, 0, GRID_X - 3, 470, 570), "label at the floor");
        assertTrue(hasMarks(image, 0, (int) WIDTH, (int) HEIGHT - 14, (int) HEIGHT), "frequencies");
    }

    @Test
    void releasedPartialsGlowAfter() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var synthesizer = new Synthesizer();
        final var viewModel = new MainViewModel(synthesizer, List.of());
        final var time = new AtomicLong();
        final var view = HeadlessToolkit.call(SpectrumView::new);
        view.setClock(time::get);
        view.setViewModel(viewModel);
        viewModel.noteOn(69);
        SynthesizerRendering.render(synthesizer, 0.1);
        final var sounding = brightness(view, time, 0);

        viewModel.noteOff(69);
        SynthesizerRendering.render(synthesizer, 0.3);
        // The picture is drawn 60 times a second
        final var fading = brightness(view, time, 5);
        final var gone = brightness(view, time, 60);

        assertTrue(sounding > 0.9, "sounding: " + sounding);
        assertTrue(fading > 0.2 && fading < 0.6, "fading: " + fading);
        assertTrue(gone < 0.03, "gone: " + gone);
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
        final var x = toColumn(440);
        var colored = 0;
        for (var column = x - 3; column <= x + 3; column++) {
            if (reader.getColor(column, (int) HEIGHT / 2).getBrightness() > 0.8) {
                colored++;
            }
        }
        assertEquals(2, colored);
    }

    private static Image draw(final MainViewModel viewModel) throws Exception {
        return HeadlessToolkit.call(() -> {
            final var view = new SpectrumView();
            view.setViewModel(viewModel);
            view.resize(WIDTH, HEIGHT);
            view.layout();
            return snapshot(view);
        });
    }

    /// Returns the hue of the line drawn at a frequency.
    private static double hueAt(final Image image, final double frequency) {
        final var color = image.getPixelReader().getColor(toColumn(frequency),
                (int) HEIGHT / 2);
        assertTrue(color.getSaturation() > 0.3, "no line at " + frequency + " Hz");
        return color.getHue();
    }

    /// Returns the brightness of the line at 440 Hz after a number of pictures.
    private static double brightness(final SpectrumView view, final AtomicLong time, final int pictures)
            throws Exception {
        final var image = HeadlessToolkit.call(() -> {
            if (pictures == 0) {
                view.resize(WIDTH, HEIGHT);
                view.layout();
            }
            for (var picture = 0; picture < pictures; picture++) {
                time.addAndGet(16_666_667);
                view.refresh();
            }
            return snapshot(view);
        });
        return image.getPixelReader().getColor(toColumn(440), (int) HEIGHT / 2 + 40).getBrightness();
    }

    /// Returns the column of the picture in which the line of a frequency is drawn.
    private static int toColumn(final double frequency) {
        return GRID_X + (int) SpectrumView.toX(frequency, WIDTH - GRID_X - 2);
    }

    /// Returns a picture on a dark screen, for which the colors are made.
    private static Image snapshot(final SpectrumView view) {
        final var parameters = new SnapshotParameters();
        parameters.setFill(Color.BLACK);
        return view.snapshot(parameters, null);
    }

    /// Returns whether anything is drawn in an area.
    private static boolean hasMarks(final Image image, final int fromX, final int toX, final int fromY,
            final int toY) {
        for (var y = fromY; y < toY; y++) {
            for (var x = fromX; x < toX; x++) {
                if (image.getPixelReader().getColor(x, y).getBrightness() > 0.3) {
                    return true;
                }
            }
        }
        return false;
    }
}
