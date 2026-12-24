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
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.RecordingMidiDevice;
import name.ulbricht.synthesizer.audio.Synthesizer;

/// Tests the picture of the notes played on a MIDI device.
class NoteHistoryViewTest {

    /// The grid has 10 columns of 50 pixels, each half a second, and 8 rows of 48 pixels.
    private static final int WIDTH = 526;
    private static final int HEIGHT = 402;
    private static final int GRID_X = 24;
    private static final int GRID_Y = 2;

    private static final int C4 = 60;

    @Test
    void everyOctaveTakesARow() {
        assertEquals(384, NoteHistoryView.toY(12, 384), 1e-9);
        assertEquals(192, NoteHistoryView.toY(C4, 384), 1e-9);
        assertEquals(0, NoteHistoryView.toY(108, 384), 1e-9);
    }

    @Test
    void barIsAsLongAsTheKeyWasHeld() throws Exception {
        InMemoryPreferencesFactory.reset();
        final var time = new AtomicLong();
        final var viewModel = new MainViewModel(new Synthesizer(),
                List.of(new MidiOutput(new RecordingMidiDevice("Test"))));
        viewModel.setSoundSource(viewModel.getSoundSources().getLast());
        viewModel.getNoteHistory().setClock(time::get);

        viewModel.noteOn(C4);
        time.addAndGet(1_000_000_000);
        viewModel.noteOff(C4);
        time.addAndGet(2_000_000_000);
        viewModel.noteOn(C4 + 12);
        time.addAndGet(1_000_000_000);

        // The first note lasted from four to three seconds ago, the second one is held since a second
        final var image = draw(viewModel);
        assertFalse(isBar(image, 90, C4));
        assertTrue(isBar(image, 110, C4));
        assertTrue(isBar(image, 190, C4));
        assertFalse(isBar(image, 210, C4));
        assertFalse(isBar(image, 390, C4 + 12));
        assertTrue(isBar(image, 410, C4 + 12));
        assertTrue(isBar(image, 498, C4 + 12));

        // Five seconds later only the held note is left, now across the whole width
        time.addAndGet(5_000_000_000L);
        final var later = draw(viewModel);
        assertFalse(isBar(later, 5, C4));
        assertTrue(isBar(later, 5, C4 + 12));
    }

    private static Image draw(final MainViewModel viewModel) throws Exception {
        return HeadlessToolkit.call(() -> {
            final var view = new NoteHistoryView();
            view.setViewModel(viewModel);
            view.resize(WIDTH, HEIGHT);
            view.layout();
            // The colors are made for a dark screen
            final var parameters = new SnapshotParameters();
            parameters.setFill(Color.BLACK);
            return view.snapshot(parameters, null);
        });
    }

    /// Returns whether the bar of a note covers a position across the grid.
    private static boolean isBar(final Image image, final int x, final int note) {
        final var y = GRID_Y + (int) NoteHistoryView.toY(note, HEIGHT - 18);
        return image.getPixelReader().getColor(GRID_X + x, y).getSaturation() > 0.3;
    }
}
