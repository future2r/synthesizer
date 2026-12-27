package name.ulbricht.synthesizer.view;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.TextAlignment;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.Chord;
import name.ulbricht.synthesizer.audio.Pitch;

/// Draws the notes that are held on a grand staff, with the name of the chord they make up, while a MIDI device
/// plays.
///
/// Clefs and accidentals are drawn with lines like on the screen of an oscilloscope. The characters for them are
/// missing in the fonts of many systems.
///
/// Positions on the staff are counted in steps from the middle C, 0, which lies halfway between the two staves. All
/// measures are relative to the distance of two lines, which is two steps.
public final class NotationView extends CanvasView {

    private static final int SEMITONES_PER_OCTAVE = 12;
    private static final int STEPS_PER_OCTAVE = 7;

    /// Number of the octave of the middle C, counted from the MIDI note 0.
    private static final int MIDDLE_OCTAVE = 5;

    /// Steps above C of the twelve semitones, a black key being the raised white one below it.
    private static final int[] STEPS = { 0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6 };

    /// The semitone whose name decides whether it is a raised A or a lowered B.
    private static final int B_FLAT = 10;

    /// Outermost position before a note is written an octave closer to the middle, two ledger lines away.
    private static final int MAX_POSITION = 14;

    /// Largest number of octaves a note is shifted by.
    private static final int MAX_SHIFT = 2;

    /// Number of line distances the height and the width have to hold, the width including the texts.
    private static final double SPACINGS_DOWN = 19;
    private static final double SPACINGS_ACROSS = 32;

    /// Width of the staff, and the positions across it.
    private static final double STAFF_WIDTH = 18;
    private static final double CLEF_X = 2;
    private static final double NOTES_X = 8.6;
    private static final double SHIFTED_NOTES_DISTANCE = 3.8;

    /// Half the size of the head of a note, and the distance of two heads side by side.
    private static final double HEAD_WIDTH = 0.66;
    private static final double HEAD_HEIGHT = 0.47;
    private static final double HEAD_DISTANCE = 1.35;
    private static final double HEAD_ANGLE = -18;
    private static final double HEAD_SHINE = 1.4;

    /// Half the length of a ledger line.
    private static final double LEDGER_WIDTH = 1.05;

    /// Distance of an accidental from its note and from the next one, and the steps between two in one column.
    private static final double ACCIDENTAL_X = 1.65;
    private static final double ACCIDENTAL_DISTANCE = 1.3;
    private static final int ACCIDENTAL_STEPS = 6;

    /// Smallest gap between what belongs to two columns of notes.
    private static final double COLUMN_GAP = 0.3;

    /// Half the width of an accidental.
    private static final double ACCIDENTAL_WIDTH = 0.6;

    /// Number of columns of accidentals that fit between the clef and the notes.
    private static final int ACCIDENTAL_COLUMNS = 2;

    private static final double GLYPH_LINE_WIDTH = 0.2;
    private static final Color STAFF_COLOR = LABEL_COLOR.deriveColor(0, 1, 1, 0.6);

    private static final String TREBLE_CLEF = """
            M -0.1 0.5 C -0.75 0.35 -0.75 -0.65 0.1 -0.65 C 0.95 -0.65 1.15 0.95 0 1 C -1.2 1 -1.6 -0.1 -1.1 -0.95
            C -0.6 -1.8 0.65 -2.3 0.65 -3.5 C 0.65 -4.2 0.35 -4.5 0.15 -4.4 C -0.3 -4.1 -0.3 -3.3 -0.2 -2.8
            L 0.4 1.8 C 0.55 2.7 -0.6 2.8 -0.7 2.1""";
    private static final String BASS_CLEF = """
            M -0.95 0.05 C -0.95 -0.7 -0.4 -1 0.1 -1 C 0.9 -1 1.2 -0.4 1.2 0.2 C 1.2 1.3 0.2 2.1 -0.9 2.6""";
    private static final String SHARP = """
            M -0.2 -1.2 L -0.2 1.3 M 0.2 -1.3 L 0.2 1.2 M -0.5 -0.3 L 0.5 -0.55 M -0.5 0.55 L 0.5 0.3""";
    private static final String FLAT = """
            M -0.3 -1.8 L -0.3 0.65 C 0 0.5 0.45 0.3 0.45 -0.05 C 0.45 -0.45 0 -0.45 -0.3 -0.1""";
    private static final String NATURAL = """
            M -0.25 -1.4 L -0.25 0.6 L 0.25 0.4 M 0.25 1.4 L 0.25 -0.6 L -0.25 -0.4""";

    private static final double MAX_CHORD_FONT_SIZE = 44;
    /// Size of the font of the chord relative to the distance of two lines.
    private static final double CHORD_FONT_SIZE = 2.6;

    /// Gap between the staff and the texts, and the raster the names of the notes stand in.
    private static final double TEXT_GAP = 14;
    private static final double NAME_WIDTH = 36;
    private static final double NAME_HEIGHT = 17;

    private final Font octaveFont = Font.font(Font.getDefault().getFamily(), FontPosture.ITALIC, 11);

    private NoteHistory history;

    /// A note on the staff.
    ///
    /// @param position   the position in steps from the middle C, after the shift
    /// @param octaves    the number of octaves the note sounds above its position
    /// @param accidental the path of the accidental, or an empty text for none
    record StaffNote(int position, int octaves, String accidental) {
    }

    /// Notes above each other that are shifted by the same number of octaves.
    ///
    /// @param x     the center of the heads, in distances of two lines
    /// @param end   the right edge of the heads
    /// @param notes the notes, the lowest first
    record Column(double x, double end, List<StaffNote> notes) {
    }

    /// Creates a new notation view.
    public NotationView() {
        // A public constructor without arguments is required, because the FXML loader creates the view
        super(NARROW_MARGIN, false);
    }

    /// Sets the view model to read the notes from.
    ///
    /// @param viewModel the view model
    public void setViewModel(final MainViewModel viewModel) {
        this.history = viewModel.getNoteHistory();
    }

    @Override
    protected boolean hasGrid() {
        return false;
    }

    @Override
    protected void drawScale(final GraphicsContext graphics, final double width, final double height) {
        final var spacing = getSpacing(width, height);
        final var center = getCenter(height);
        final var staffWidth = STAFF_WIDTH * spacing;

        graphics.setStroke(STAFF_COLOR);
        graphics.setLineWidth(1);
        for (var position = 2; position <= 10; position += 2) {
            strokeHorizontalLine(graphics, center - position * spacing / 2, staffWidth);
            strokeHorizontalLine(graphics, center + position * spacing / 2, staffWidth);
        }
        strokeVerticalLine(graphics, 0, center - 5 * spacing, center + 5 * spacing);

        drawClefs(graphics, center, spacing);
    }

    /// Draws the clefs of the two staves.
    ///
    /// @param graphics the graphics to draw on
    /// @param center   the position of the middle C
    /// @param spacing  the distance of two lines
    private static void drawClefs(final GraphicsContext graphics, final double center, final double spacing) {
        // The treble clef winds around the line of the G above the middle C, the bass clef starts at the F below
        final var x = CLEF_X * spacing;
        final var bassY = center + 2 * spacing;
        strokeGlyph(graphics, TREBLE_CLEF, x, center - 2 * spacing, spacing, LABEL_COLOR);
        fillDot(graphics, x - 0.5 * spacing, center + 0.1 * spacing, 0.27 * spacing);
        strokeGlyph(graphics, BASS_CLEF, x, bassY, spacing, LABEL_COLOR);
        fillDot(graphics, x - 0.7 * spacing, bassY + 0.1 * spacing, 0.3 * spacing);
        fillDot(graphics, x + 1.75 * spacing, bassY - 0.5 * spacing, 0.17 * spacing);
        fillDot(graphics, x + 1.75 * spacing, bassY + 0.5 * spacing, 0.17 * spacing);
    }

    @Override
    protected void drawTraces(final GraphicsContext graphics, final double width, final double height) {
        if (this.history == null) {
            return;
        }

        final var held = this.history.getHeldNotes();
        if (held.isEmpty()) {
            return;
        }

        final var spacing = getSpacing(width, height);
        final var center = getCenter(height);

        final var columns = toColumns(toStaffNotes(held));
        for (final var column : columns) {
            drawNotes(graphics, column.x() * spacing, center, spacing, column.notes());
        }

        // Only a chord of many accidentals in several octaves needs more room than the staff has
        final var end = getEnd(columns) + COLUMN_GAP;
        if (end > STAFF_WIDTH) {
            graphics.setStroke(STAFF_COLOR);
            graphics.setLineWidth(1);
            for (var position = 2; position <= 10; position += 2) {
                strokeStaffExtension(graphics, center - position * spacing / 2, end * spacing, spacing);
                strokeStaffExtension(graphics, center + position * spacing / 2, end * spacing, spacing);
            }
        }

        final var textX = Math.max(STAFF_WIDTH, end) * spacing + TEXT_GAP;
        drawTexts(graphics, textX, center, width - textX, spacing, held);
    }

    /// Draws notes that belong to the same shift by octaves, one above the other.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the center of the heads
    /// @param center   the position of the middle C
    /// @param spacing  the distance of two lines
    /// @param notes    the notes, the lowest first
    private void drawNotes(final GraphicsContext graphics, final double x, final double center, final double spacing,
            final List<StaffNote> notes) {
        drawAccidentals(graphics, x, center, spacing, notes);

        final var sides = toSides(notes);
        for (var index = 0; index < notes.size(); index++) {
            final var position = notes.get(index).position();
            final var headX = x + sides.get(index) * HEAD_DISTANCE * spacing;

            graphics.setStroke(STAFF_COLOR);
            graphics.setLineWidth(1);
            if (position == 0) {
                strokeLedgerLine(graphics, headX, center, spacing);
            }
            for (var line = 12; line <= Math.abs(position); line += 2) {
                strokeLedgerLine(graphics, headX, center - Math.signum(position) * line * spacing / 2, spacing);
            }

            graphics.save();
            graphics.translate(headX, center - position * spacing / 2);
            graphics.rotate(HEAD_ANGLE);
            graphics.setFill(toShine(PRIMARY_COLOR));
            fillHead(graphics, spacing * HEAD_SHINE);
            graphics.setFill(PRIMARY_COLOR);
            fillHead(graphics, spacing);
            graphics.restore();
        }

        drawOctaveMark(graphics, x, center, spacing, notes);
    }

    /// Draws the accidentals of notes above each other, further to the left where they would run into each other.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the center of the heads
    /// @param center   the position of the middle C
    /// @param spacing  the distance of two lines
    /// @param notes    the notes, the lowest first
    private static void drawAccidentals(final GraphicsContext graphics, final double x, final double center,
            final double spacing, final List<StaffNote> notes) {
        final var columns = toAccidentalColumns(notes);
        for (var index = 0; index < notes.size(); index++) {
            final var note = notes.get(index);
            if (!note.accidental().isEmpty()) {
                strokeGlyph(graphics, note.accidental(),
                        x - (ACCIDENTAL_X + columns.get(index) * ACCIDENTAL_DISTANCE) * spacing,
                        center - note.position() * spacing / 2, spacing, PRIMARY_COLOR);
            }
        }
    }

    /// Draws the mark telling that notes sound one or two octaves away from where they are written.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the center of the heads
    /// @param center   the position of the middle C
    /// @param spacing  the distance of two lines
    /// @param notes    the notes, the lowest first
    private void drawOctaveMark(final GraphicsContext graphics, final double x, final double center,
            final double spacing, final List<StaffNote> notes) {
        final var octaves = notes.getFirst().octaves();
        if (octaves == 0) {
            return;
        }

        final var above = octaves > 0;
        final var text = (Math.abs(octaves) == 1 ? "8v" : "15m") + (above ? "a" : "b");
        // Outside of the staff, or of the outermost note if that one lies outside itself
        final var position = above
                ? Math.max(notes.getLast().position(), 10)
                : Math.min(notes.getFirst().position(), -10);

        graphics.save();
        graphics.setFont(this.octaveFont);
        graphics.setFill(SECONDARY_COLOR);
        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.setTextBaseline(above ? VPos.BOTTOM : VPos.TOP);
        graphics.fillText(text, x, center - (position + Math.signum(octaves)) * spacing / 2);
        graphics.restore();
    }

    /// Draws the name of the chord and the names of the notes.
    ///
    /// @param graphics the graphics to draw on
    /// @param x        the left edge
    /// @param center   the vertical center
    /// @param width    the width of the area
    /// @param spacing  the distance of two lines of the staff
    /// @param held     the MIDI note numbers, the lowest first
    private static void drawTexts(final GraphicsContext graphics, final double x, final double center,
            final double width, final double spacing, final List<Integer> held) {
        final var fontSize = Math.min(spacing * CHORD_FONT_SIZE, MAX_CHORD_FONT_SIZE);
        final var namesPerRow = Math.max((int) (width / NAME_WIDTH), 1);
        final var rows = (held.size() + namesPerRow - 1) / namesPerRow;
        final var chordY = center - (rows - 1) * NAME_HEIGHT / 2;

        graphics.setTextAlign(TextAlignment.LEFT);
        Chord.find(held).ifPresent(chord -> {
            graphics.save();
            graphics.setFont(Font.font(fontSize));
            graphics.setFill(PRIMARY_COLOR);
            graphics.fillText(chord.getName(), x, chordY, width);
            graphics.restore();
        });

        graphics.setFill(LABEL_COLOR);
        for (var index = 0; index < held.size(); index++) {
            graphics.fillText(Pitch.getName(held.get(index)), x + index % namesPerRow * NAME_WIDTH,
                    chordY + NAME_HEIGHT * (1.2 + index / namesPerRow));
        }
    }

    /// Converts notes into the way they are written.
    ///
    /// @param midiNotes the MIDI note numbers, the lowest first
    /// @return the notes on the staff in the same order
    static List<StaffNote> toStaffNotes(final List<Integer> midiNotes) {
        final var notes = new ArrayList<StaffNote>();
        for (final var midiNote : midiNotes) {
            notes.add(toStaffNote(midiNote));
        }

        // Next to its raised or lowered neighbor a note needs a sign of its own
        notes.replaceAll(note -> note.accidental().isEmpty() && sharesPosition(note, notes)
                ? new StaffNote(note.position(), note.octaves(), NATURAL)
                : note);
        return notes;
    }

    /// Converts a note into the way it is written on its own.
    ///
    /// @param midiNote the MIDI note number
    /// @return the note on the staff
    private static StaffNote toStaffNote(final int midiNote) {
        final var semitone = midiNote % SEMITONES_PER_OCTAVE;
        var position = (midiNote / SEMITONES_PER_OCTAVE - MIDDLE_OCTAVE) * STEPS_PER_OCTAVE + STEPS[semitone];
        var accidental = Pitch.isSharp(midiNote) ? SHARP : "";
        // The name of the note tells which of the two ways the language prefers
        if (semitone == B_FLAT && Messages.getString("note.10.accidental").equals("flat")) {
            position++;
            accidental = FLAT;
        }

        var octaves = 0;
        while (position > MAX_POSITION) {
            position -= STEPS_PER_OCTAVE;
            octaves++;
        }
        while (position < -MAX_POSITION) {
            position += STEPS_PER_OCTAVE;
            octaves--;
        }
        return new StaffNote(position, octaves, accidental);
    }

    /// Returns whether another note is written at the same position.
    ///
    /// @param note  the note
    /// @param notes all notes, including the note itself
    /// @return `true` if there is another one
    private static boolean sharesPosition(final StaffNote note, final List<StaffNote> notes) {
        return notes.stream().anyMatch(other -> other != note && other.position() == note.position()
                && other.octaves() == note.octaves());
    }

    /// Arranges notes in columns, one for each number of octaves they are shifted by.
    ///
    /// The notes shifted the least come first. A column moves to the right as far as its accidentals and the notes
    /// before it require. Notes shifted up and down by the same number stand above each other.
    ///
    /// @param notes the notes, the lowest first
    /// @return the columns that have notes
    static List<Column> toColumns(final List<StaffNote> notes) {
        final var columns = new ArrayList<Column>();
        for (var shift = 0; shift <= MAX_SHIFT; shift++) {
            final var octaves = shift;
            final var up = notes.stream().filter(note -> note.octaves() == octaves).toList();
            final var down = notes.stream().filter(note -> octaves > 0 && note.octaves() == -octaves).toList();
            if (up.isEmpty() && down.isEmpty()) {
                continue;
            }

            final var regularX = NOTES_X + shift * SHIFTED_NOTES_DISTANCE;
            final var accidentals = Math.max(countAccidentalColumns(up), countAccidentalColumns(down));
            final var x = columns.isEmpty()
                    ? toFirstColumnX(regularX, accidentals)
                    : toNextColumnX(regularX, accidentals, getEnd(columns));

            for (final var column : List.of(up, down)) {
                if (!column.isEmpty()) {
                    final var end = x + Collections.max(toSides(column)) * HEAD_DISTANCE + LEDGER_WIDTH;
                    columns.add(new Column(x, end, column));
                }
            }
        }
        return columns;
    }

    /// Returns the position of the first column. Many accidentals would run into the clef, so the notes make room
    /// for them.
    ///
    /// @param regularX    the position with few accidentals
    /// @param accidentals the number of columns the accidentals take
    /// @return the center of the heads
    private static double toFirstColumnX(final double regularX, final int accidentals) {
        return regularX + Math.max(accidentals - ACCIDENTAL_COLUMNS, 0) * ACCIDENTAL_DISTANCE;
    }

    /// Returns the position of a column that keeps clear of the ones before it.
    ///
    /// @param regularX    the position if there is enough room
    /// @param accidentals the number of columns the accidentals take
    /// @param previousEnd the right edge of the columns before
    /// @return the center of the heads
    private static double toNextColumnX(final double regularX, final int accidentals, final double previousEnd) {
        final var room = accidentals > 0
                ? ACCIDENTAL_X + (accidentals - 1) * ACCIDENTAL_DISTANCE + ACCIDENTAL_WIDTH
                : LEDGER_WIDTH;
        return Math.max(regularX, previousEnd + COLUMN_GAP + room);
    }

    /// Returns the right edge of all columns, 0 if there are none.
    private static double getEnd(final List<Column> columns) {
        return columns.stream().mapToDouble(Column::end).max().orElse(0);
    }

    /// Returns how many columns the accidentals of notes above each other take.
    private static int countAccidentalColumns(final List<StaffNote> notes) {
        return notes.stream().allMatch(note -> note.accidental().isEmpty())
                ? 0
                : Collections.max(toAccidentalColumns(notes)) + 1;
    }

    /// Returns how far each note has to be moved to the right to stay clear of the ones below it.
    ///
    /// @param notes the notes, the lowest first
    /// @return the number of heads per note
    static List<Integer> toSides(final List<StaffNote> notes) {
        final var sides = new ArrayList<Integer>();
        for (final var note : notes) {
            var side = 0;
            var index = 0;
            while (index < sides.size()) {
                if (sides.get(index) == side && note.position() - notes.get(index).position() <= 1) {
                    side++;
                    index = 0;
                } else {
                    index++;
                }
            }
            sides.add(side);
        }
        return sides;
    }

    /// Returns how many columns of accidentals stand between the one of each note and its head.
    ///
    /// @param notes the notes, the lowest first
    /// @return the number of columns per note, 0 for a note without an accidental
    static List<Integer> toAccidentalColumns(final List<StaffNote> notes) {
        final var columns = new ArrayList<>(Collections.nCopies(notes.size(), 0));
        final var lowestPositions = new ArrayList<Integer>();
        for (var index = notes.size() - 1; index >= 0; index--) {
            final var note = notes.get(index);
            if (note.accidental().isEmpty()) {
                continue;
            }
            var column = 0;
            while (column < lowestPositions.size()
                    && lowestPositions.get(column) - note.position() < ACCIDENTAL_STEPS) {
                column++;
            }
            if (column < lowestPositions.size()) {
                lowestPositions.set(column, note.position());
            } else {
                lowestPositions.add(note.position());
            }
            columns.set(index, column);
        }
        return columns;
    }

    private static double getSpacing(final double width, final double height) {
        return Math.min((height + BOTTOM_MARGIN) / SPACINGS_DOWN, width / SPACINGS_ACROSS);
    }

    /// Returns the position of the middle C, in the middle of the screen including the margin without a label.
    private static double getCenter(final double height) {
        return Math.floor((height + BOTTOM_MARGIN) / 2);
    }

    private static void strokeStaffExtension(final GraphicsContext graphics, final double y, final double end,
            final double spacing) {
        final var pixel = Math.floor(y) + 0.5;
        graphics.strokeLine(STAFF_WIDTH * spacing, pixel, end, pixel);
    }

    private static void strokeLedgerLine(final GraphicsContext graphics, final double x, final double y,
            final double spacing) {
        final var pixel = Math.floor(y) + 0.5;
        graphics.strokeLine(x - LEDGER_WIDTH * spacing, pixel, x + LEDGER_WIDTH * spacing, pixel);
    }

    private static void fillHead(final GraphicsContext graphics, final double size) {
        graphics.fillOval(-HEAD_WIDTH * size, -HEAD_HEIGHT * size, 2 * HEAD_WIDTH * size, 2 * HEAD_HEIGHT * size);
    }

    private static void fillDot(final GraphicsContext graphics, final double x, final double y, final double radius) {
        graphics.setFill(LABEL_COLOR);
        graphics.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    private static void strokeGlyph(final GraphicsContext graphics, final String path, final double x, final double y,
            final double spacing, final Color color) {
        graphics.save();
        graphics.translate(x, y);
        graphics.scale(spacing, spacing);
        graphics.setLineWidth(GLYPH_LINE_WIDTH);
        graphics.setLineCap(StrokeLineCap.ROUND);
        graphics.setStroke(color);
        graphics.beginPath();
        graphics.appendSVGPath(path);
        graphics.stroke();
        graphics.restore();
    }
}
