package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.audio.AdditiveInstrument;

/// Tests the picture of an instrument: bars in the upper half, decay curves in the lower one.
class InstrumentViewTest {

    private static final int WIDTH = 600;
    private static final int HEIGHT = 400;

    @Test
    void everyPartialHasABar() throws Exception {
        final var organ = draw(AdditiveInstrument.ORGAN);

        // Just above the axis of the upper panel, where all bars end
        var bars = 0;
        var inBar = false;
        for (var x = 0; x < WIDTH; x++) {
            final var bar = isBar(organ.getPixelReader().getColor(x, HEIGHT / 2 - 14));
            if (bar && !inBar) {
                bars++;
            }
            inBar = bar;
        }
        assertEquals(AdditiveInstrument.ORGAN.getPartials().size(), bars);
    }

    @Test
    void onlyAFadingInstrumentHasFallingCurves() throws Exception {
        assertTrue(hasCurveNearTheFloor(draw(AdditiveInstrument.PIANO)));
        assertFalse(hasCurveNearTheFloor(draw(AdditiveInstrument.ORGAN)));
    }

    @Test
    void bothPanelsHaveAnAxis() throws Exception {
        final var reader = draw(AdditiveInstrument.CLARINET).getPixelReader();

        // The clarinet has no bar in the middle, and its curves are colored
        var lines = 0;
        for (var y = HEIGHT / 2 - 20; y < HEIGHT; y++) {
            final var color = reader.getColor(WIDTH / 2, y);
            if (color.getBrightness() > 0.1 && color.getSaturation() < 0.1) {
                lines++;
            }
        }
        assertEquals(2, lines);
    }

    private static Image draw(final AdditiveInstrument instrument) throws Exception {
        return HeadlessToolkit.call(() -> {
            final var view = new InstrumentView();
            view.setInstrument(instrument);
            view.resize(WIDTH, HEIGHT);
            view.layout();
            // The colors are made for a dark screen
            final var parameters = new SnapshotParameters();
            parameters.setFill(Color.BLACK);
            return view.snapshot(parameters, null);
        });
    }

    private static boolean hasCurveNearTheFloor(final Image image) {
        for (var x = 0; x < WIDTH; x++) {
            final var color = image.getPixelReader().getColor(x, HEIGHT - 20);
            if (color.getRed() > color.getBlue() + 0.2) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBar(final Color color) {
        return color.getGreen() > color.getRed() + 0.2;
    }
}
