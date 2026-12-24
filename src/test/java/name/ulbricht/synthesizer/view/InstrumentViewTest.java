package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import name.ulbricht.synthesizer.audio.AdditiveInstrument;

/// Tests the picture of an instrument: bars in the upper half, the course of a note in the lower one.
class InstrumentViewTest {

    /// The grid has 10 columns of 60 pixels and 8 rows of 50 pixels.
    private static final int WIDTH = 604;
    private static final int HEIGHT = 418;
    private static final int GRID = 2;

    @ParameterizedTest
    @EnumSource
    void everyPartialHasABar(final AdditiveInstrument instrument) throws Exception {
        final var reader = draw(instrument).getPixelReader();

        // Just above the axis all bars end on
        var bars = 0;
        var inBar = false;
        for (var x = 0; x < WIDTH; x++) {
            final var color = reader.getColor(x, GRID + 147);
            final var bar = color.getGreen() > 0.8 && color.getGreen() > color.getRed() + 0.2;
            if (bar && !inBar) {
                bars++;
            }
            inBar = bar;
        }
        assertEquals(instrument.getPartials().size(), bars);
    }

    @Test
    void partialsOfAStringStandAtEqualDistances() {
        final var organ = AdditiveInstrument.ORGAN.getPartials();
        assertEquals(100, InstrumentView.toX(1, organ, 850), 1e-9);
        assertEquals(800, InstrumentView.toX(8, organ, 850), 1e-9);
        // The scale of a single sine does not end at its only partial
        assertEquals(100, InstrumentView.toX(1, AdditiveInstrument.SINE.getPartials(), 350), 1e-9);
    }

    @Test
    void everyBarShowsItsRatio() {
        final var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            assertEquals(List.of("0,5", "1", "1,2", "1,5", "2", "2,5"),
                    InstrumentView.toRatioLabels(AdditiveInstrument.CHURCH_BELL.getPartials()));
            assertEquals(List.of("1", "2", "3", "4", "6", "8"),
                    InstrumentView.toRatioLabels(AdditiveInstrument.ORGAN.getPartials()));

            // The highest partial of the piano lies at 16.6, but it is the sixteenth of a string
            final var piano = InstrumentView.toRatioLabels(AdditiveInstrument.PIANO.getPartials());
            assertEquals(IntStream.rangeClosed(1, 16).mapToObj(String::valueOf).toList(), piano);
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    @Test
    void loudnessFollowsTheEnvelopeAndTheDecayTimes() {
        final var organ = AdditiveInstrument.ORGAN;
        assertEquals(0, InstrumentView.getLoudness(organ, 0.5, 0), 1e-9);
        assertEquals(0.5, InstrumentView.getLoudness(organ, 0.5, 0.005), 1e-9);
        assertEquals(1, InstrumentView.getLoudness(organ, 0.5, 0.010), 1e-9);
        assertEquals(1, InstrumentView.getLoudness(organ, 0.5, 0.5), 1e-9);
        assertEquals(0.5, InstrumentView.getLoudness(organ, 0.5, 0.540), 1e-9);
        assertEquals(0, InstrumentView.getLoudness(organ, 0.5, 0.580), 1e-9);

        // The key is held until the longest partial has fallen by 20 decibels, and the others have gone further
        final var piano = AdditiveInstrument.PIANO;
        final var holdTime = InstrumentView.getHoldTime(piano.getPartials());
        assertEquals(5.0 / 3, holdTime, 1e-9);
        final var loudness = InstrumentView.getLoudness(piano, holdTime, holdTime);
        assertTrue(loudness > 0 && loudness < 0.1, "loudness " + loudness);
    }

    @Test
    void onlyAFadingInstrumentFallsWhileTheKeyIsHeld() throws Exception {
        // The organ is held for 5 columns, the piano for more than 8
        assertTrue(getCurveTop(draw(AdditiveInstrument.ORGAN), 280) < 240);
        assertTrue(getCurveTop(draw(AdditiveInstrument.PIANO), 280) > 350);
    }

    @Test
    void nextInstrumentReplacesThePictureAtOnce() throws Exception {
        final var expected = draw(AdditiveInstrument.SINE);
        final var image = HeadlessToolkit.call(() -> {
            final var view = createView(AdditiveInstrument.PIANO);
            view.setInstrument(AdditiveInstrument.SINE);
            return snapshot(view);
        });
        for (var y = 0; y < HEIGHT; y++) {
            for (var x = 0; x < WIDTH; x++) {
                assertEquals(expected.getPixelReader().getArgb(x, y), image.getPixelReader().getArgb(x, y));
            }
        }
    }

    private static Image draw(final AdditiveInstrument instrument) throws Exception {
        return HeadlessToolkit.call(() -> snapshot(createView(instrument)));
    }

    private static InstrumentView createView(final AdditiveInstrument instrument) {
        final var view = new InstrumentView();
        view.setInstrument(instrument);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        return view;
    }

    private static Image snapshot(final InstrumentView view) {
        // The colors are made for a dark screen
        final var parameters = new SnapshotParameters();
        parameters.setFill(Color.BLACK);
        return view.snapshot(parameters, null);
    }

    /// Returns the highest row of the curve in a column.
    private static int getCurveTop(final Image image, final int x) {
        for (var y = HEIGHT / 2; y < HEIGHT; y++) {
            final var color = image.getPixelReader().getColor(x, y);
            if (color.getRed() > 0.6 && color.getRed() > color.getBlue() + 0.2) {
                return y;
            }
        }
        return HEIGHT;
    }
}
