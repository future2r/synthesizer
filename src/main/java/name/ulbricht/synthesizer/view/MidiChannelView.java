package name.ulbricht.synthesizer.view;

import javafx.beans.InvalidationListener;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.MidiProgram;

/// Draws the settings of the channel a MIDI device plays on: the selected program among the ones of its group, and
/// the values sent for volume, balance and concert pitch.
///
/// These are the values sent to the device. What it makes of them cannot be known.
public final class MidiChannelView extends CanvasView {

    /// Number of programs General MIDI combines into a group, shown in two columns.
    private static final int GROUP_SIZE = 8;
    private static final int PROGRAMS_PER_COLUMN = GROUP_SIZE / 2;

    /// Largest height of the bar behind the selected program.
    private static final double MAX_SELECTION_HEIGHT = 28;

    /// Number of values below the programs.
    private static final int VALUES = 3;

    /// Largest value of a controller.
    private static final int MAX_VALUE = 127;

    /// Deviation of the tuning at the ends of its bar in cents, the range of the pitch bend.
    private static final double MAX_CENTS = 200;

    private static final double TEXT_MARGIN = 7;
    private static final double NUMBER_WIDTH = 28;

    /// Start and width of the bars relative to the width of the area.
    private static final double BAR_START = 0.3;
    private static final double BAR_WIDTH = 0.48;
    private static final double BAR_HEIGHT = 8;
    private static final double MARKER_WIDTH = 3;
    private static final double SHINE_WIDTH = 2;

    private static final Color FRAME_COLOR = SECONDARY_COLOR.deriveColor(0, 1, 1, 0.45);
    private static final Color SELECTED_TEXT_COLOR = Color.rgb(0x05, 0x12, 0x0C);

    private MainViewModel viewModel;

    /// Creates a new view of a MIDI channel.
    public MidiChannelView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
        super(NARROW_MARGIN, false);
    }

    /// Sets the view model to read the settings from. The view redraws itself when one of them changes.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.viewModel = viewModel;

        final InvalidationListener listener = _ -> {
            refreshScale();
            refresh();
        };
        viewModel.midiProgramProperty().addListener(listener);
        viewModel.volumeProperty().addListener(listener);
        viewModel.balanceProperty().addListener(listener);
        viewModel.concertPitchProperty().addListener(listener);
        listener.invalidated(null);
    }

    @Override
    protected boolean hasGrid() {
        return false;
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        if (this.viewModel == null) {
            return;
        }

        graphics.setStroke(AXIS_COLOR);
        graphics.setLineWidth(1);
        strokeHorizontalLine(graphics, height / 2, width);

        final var first = getFirstProgram(this.viewModel.getMidiProgram());
        drawLabelBelow(graphics, Messages.getString("view.midi.group").formatted(first + 1, first + GROUP_SIZE), 0,
                height, TextAlignment.LEFT);
        drawLabelBelow(graphics, Messages.getString("view.midi.channel"), width, height, TextAlignment.RIGHT);

        graphics.setTextAlign(TextAlignment.LEFT);
        graphics.setTextBaseline(VPos.CENTER);
        graphics.fillText(Messages.getString("view.midi.volume"), TEXT_MARGIN, getValueY(0, height));
        graphics.fillText(Messages.getString("view.midi.balance"), TEXT_MARGIN, getValueY(1, height));
        graphics.fillText(Messages.getString("view.midi.tuning"), TEXT_MARGIN, getValueY(2, height));
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.viewModel == null) {
            return;
        }

        graphics.setTextBaseline(VPos.CENTER);
        drawPrograms(graphics, width, height / 2);

        final var volume = MidiOutput.toVolume(this.viewModel.getVolume());
        final var volumeWidth = (double) volume / MAX_VALUE * BAR_WIDTH * width;
        drawValue(graphics, width, getValueY(0, height), 0, volumeWidth, toText(volume));

        final var pan = MidiOutput.toPan(this.viewModel.getBalance());
        drawMarker(graphics, width, getValueY(1, height), (double) pan / MAX_VALUE, toText(pan));

        final var cents = toCents(this.viewModel.getConcertPitch().getFrequency());
        drawMarker(graphics, width, getValueY(2, height), 0.5 + cents / MAX_CENTS / 2,
                Messages.getString("view.midi.cents").formatted(cents == 0 ? "0" : "%+d".formatted(cents)));
    }

    /// Draws the programs of the group, the selected one inverted.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param height   the height of the area
    private void drawPrograms(final GraphicsContext graphics, final double width, final double height) {
        final var selected = this.viewModel.getMidiProgram();
        final var first = getFirstProgram(selected);
        final var columnWidth = Math.floor(width / 2);
        final var rowHeight = height / PROGRAMS_PER_COLUMN;

        graphics.setTextAlign(TextAlignment.LEFT);
        for (var index = 0; index < GROUP_SIZE; index++) {
            final var program = new MidiProgram(first + index);
            final var x = index / PROGRAMS_PER_COLUMN * columnWidth;
            final var top = Math.round(index % PROGRAMS_PER_COLUMN * rowHeight);
            final var isSelected = program.equals(selected);
            if (isSelected) {
                graphics.setFill(PRIMARY_COLOR);
                final var markerHeight = Math.min(Math.floor(rowHeight), MAX_SELECTION_HEIGHT);
                graphics.fillRect(x, top + Math.floor((rowHeight - markerHeight) / 2), columnWidth, markerHeight);
            }

            final var y = top + rowHeight / 2;
            // The standard counts from 1, the messages from 0
            graphics.setFill(isSelected ? SELECTED_TEXT_COLOR : LABEL_COLOR);
            graphics.fillText("%03d".formatted(program.number() + 1), x + TEXT_MARGIN, y);
            graphics.setFill(isSelected ? SELECTED_TEXT_COLOR : PRIMARY_COLOR);
            graphics.fillText(Messages.getString(program.getKey()), x + TEXT_MARGIN + NUMBER_WIDTH, y,
                    columnWidth - 2 * TEXT_MARGIN - NUMBER_WIDTH);
        }
    }

    /// Draws a value that has its zero in the middle as a marker in a bar.
    ///
    /// @param graphics the graphics to draw on
    /// @param width    the width of the area
    /// @param y        the vertical center
    /// @param fraction the position in the bar from 0 to 1
    /// @param text     the value as a text
    private void drawMarker(final GraphicsContext graphics, final double width, final double y, final double fraction,
            final String text) {
        drawValue(graphics, width, y, fraction * (BAR_WIDTH * width - MARKER_WIDTH), MARKER_WIDTH, text);
    }

    /// Draws a value as a bar with its number.
    ///
    /// @param graphics   the graphics to draw on
    /// @param width      the width of the area
    /// @param y          the vertical center
    /// @param start      the start of the filled part within the bar
    /// @param valueWidth the width of the filled part
    /// @param text       the value as a text
    private void drawValue(final GraphicsContext graphics, final double width, final double y, final double start,
            final double valueWidth, final String text) {
        final var x = Math.floor(BAR_START * width);
        final var top = Math.floor(y - BAR_HEIGHT / 2);

        graphics.setStroke(FRAME_COLOR);
        graphics.setLineWidth(1);
        graphics.strokeRect(x + 0.5, top + 0.5, Math.floor(BAR_WIDTH * width) - 1, BAR_HEIGHT - 1);

        if (valueWidth > 0) {
            graphics.setFill(toShine(SECONDARY_COLOR));
            graphics.fillRect(x + start - SHINE_WIDTH, top - SHINE_WIDTH, valueWidth + 2 * SHINE_WIDTH,
                    BAR_HEIGHT + 2 * SHINE_WIDTH);
            graphics.setFill(SECONDARY_COLOR);
            graphics.fillRect(x + start, top, valueWidth, BAR_HEIGHT);
        }

        graphics.setFill(SECONDARY_COLOR);
        graphics.setTextAlign(TextAlignment.RIGHT);
        graphics.fillText(text, width - TEXT_MARGIN, y);
    }

    /// Returns the number of the first program of the group a program belongs to.
    ///
    /// @param program the program
    /// @return the number, counted from 0
    static int getFirstProgram(final MidiProgram program) {
        return program.number() / GROUP_SIZE * GROUP_SIZE;
    }

    /// Converts a concert pitch into its deviation from the 440 Hz a device is tuned to.
    ///
    /// @param frequency the frequency of A4 in Hertz
    /// @return the deviation in cents, hundredths of a semitone
    static int toCents(final double frequency) {
        return (int) Math.round(1200 * Math.log(frequency / MidiOutput.DEVICE_PITCH) / Math.log(2));
    }

    private static String toText(final int value) {
        return value + "/" + MAX_VALUE;
    }

    private static double getValueY(final int index, final double height) {
        return height / 2 + (index + 0.5) * height / 2 / VALUES;
    }
}
