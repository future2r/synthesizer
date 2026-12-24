package name.ulbricht.synthesizer.view;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.audio.Pitch;

/// Draws the notes of the last seconds as bars that move to the left, while a MIDI device plays.
///
/// A bar is as long as its key was held. How long the note sounded is not known, because the sound of the device
/// does not pass through the application.
public final class NoteHistoryView extends CanvasView {

    /// Number of semitones a row of the grid covers.
    private static final int SEMITONES_PER_ROW = 12;

    /// Note at the bottom edge, the C below the lowest key, which puts every C on a line of the grid.
    private static final int BOTTOM_NOTE = Pitch.HIGHEST_NOTE - ROWS * SEMITONES_PER_ROW;

    /// Rows with a label, leaving out the ones at the edges.
    private static final int FIRST_LABELED_ROW = 2;

    /// Time a column of the grid covers, in seconds.
    private static final double TIME_PER_COLUMN = NoteHistory.WINDOW / 1e9 / COLUMNS;

    private static final double MIN_BAR_HEIGHT = 2;
    private static final double SHINE_WIDTH = 2;

    /// Opacity of the bar of a note that has been released.
    private static final double RELEASED_OPACITY = 0.7;

    /// Distance of a label from the left edge of the grid.
    private static final double LABEL_MARGIN = 5;

    private NoteHistory history;

    /// Creates a new view of the note history.
    public NoteHistoryView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
        super(LABELED_MARGIN, false);
    }

    /// Sets the view model to read the notes from.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.history = viewModel.getNoteHistory();
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        drawTimePerColumn(graphics, width, height, TIME_PER_COLUMN);

        graphics.setTextAlign(TextAlignment.RIGHT);
        graphics.setTextBaseline(VPos.CENTER);
        for (var row = FIRST_LABELED_ROW; row < ROWS; row++) {
            final var note = BOTTOM_NOTE + row * SEMITONES_PER_ROW;
            graphics.fillText(Pitch.getName(note), -LABEL_MARGIN, toY(note, height));
        }
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.history == null) {
            return;
        }

        final var now = this.history.getTime();
        final var barHeight = Math.max(MIN_BAR_HEIGHT, Math.floor(height / (ROWS * SEMITONES_PER_ROW)));

        for (final var entry : this.history.getEntries()) {
            final var start = toX(entry.start(), now, width);
            final var end = entry.isHeld() ? width : toX(entry.end(), now, width);
            if (end <= 0) {
                continue;
            }

            final var x = Math.max(start, 0);
            // A key that was only tapped would leave nothing to see
            final var barWidth = Math.max(end - x, 1);
            final var y = Math.round(toY(entry.note(), height) - barHeight / 2);
            final var color = toNoteColor(entry.note());
            if (entry.isHeld()) {
                graphics.setFill(toShine(color));
                graphics.fillRect(x, y - SHINE_WIDTH, barWidth, barHeight + 2 * SHINE_WIDTH);
                graphics.setFill(color);
            } else {
                graphics.setFill(color.deriveColor(0, 1, 1, RELEASED_OPACITY));
            }
            graphics.fillRect(x, y, barWidth, barHeight);
        }
    }

    /// Converts a time into a position across the area.
    ///
    /// @param time  the time in nanoseconds
    /// @param now   the current time in nanoseconds, which is at the right edge
    /// @param width the width of the area
    /// @return the position, negative for a time that is no longer shown
    static double toX(final long time, final long now, final double width) {
        return width - (double) (now - time) / NoteHistory.WINDOW * width;
    }

    /// Converts a note into a position down the area.
    ///
    /// @param note   the MIDI note number
    /// @param height the height of the area
    /// @return the position, a line of the grid for every C
    static double toY(final int note, final double height) {
        return height - (double) (note - BOTTOM_NOTE) / (ROWS * SEMITONES_PER_ROW) * height;
    }
}
