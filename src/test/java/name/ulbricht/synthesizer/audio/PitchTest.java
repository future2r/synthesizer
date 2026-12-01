package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/// Tests the conversion between MIDI note numbers, frequencies and note names.
class PitchTest {

    /// Deviation two frequencies may show and still count as equal.
    private static final double TOLERANCE = 1e-9;

    private Locale defaultLocale;

    @BeforeEach
    void rememberLocale() {
        this.defaultLocale = Locale.getDefault();
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(this.defaultLocale);
    }

    @Test
    void frequencyOfA4IsTheConcertPitch() {
        assertEquals(415, Pitch.toFrequency(69, 415), TOLERANCE);
        assertEquals(440, Pitch.toFrequency(69, 440), TOLERANCE);
        assertEquals(442, Pitch.toFrequency(69, 442), TOLERANCE);
    }

    @Test
    void frequencyDoublesPerOctave() {
        assertEquals(220, Pitch.toFrequency(57, 440), TOLERANCE);
        assertEquals(880, Pitch.toFrequency(81, 440), TOLERANCE);

        // The lowest key of a piano lies four octaves below A4
        assertEquals(27.5, Pitch.toFrequency(Pitch.LOWEST_NOTE, 440), TOLERANCE);
    }

    @Test
    void blackKeysFollowThePatternOfAnOctave() {
        final var sharp = new boolean[] {
            false, true, false, true, false, false, true, false, true, false, true, false };

        for (var semitone = 0; semitone < sharp.length; semitone++) {
            assertEquals(sharp[semitone], Pitch.isSharp(60 + semitone), "semitone " + semitone);
        }
    }

    @Test
    void keyboardHasFiftyTwoWhiteAndThirtySixBlackKeys() {
        var white = 0;
        var black = 0;

        for (var note = Pitch.LOWEST_NOTE; note <= Pitch.HIGHEST_NOTE; note++) {
            if (Pitch.isSharp(note)) {
                black++;
            } else {
                white++;
            }
        }

        assertEquals(52, white);
        assertEquals(36, black);
    }

    @Test
    void noteNamesFollowTheEnglishNotation() {
        Locale.setDefault(Locale.ENGLISH);

        assertEquals("A0", Pitch.getName(Pitch.LOWEST_NOTE));
        assertEquals("C8", Pitch.getName(Pitch.HIGHEST_NOTE));
        assertEquals("A#7", Pitch.getName(106));
        assertEquals("B7", Pitch.getName(107));
    }

    @Test
    void noteNamesFollowTheGermanNotation() {
        Locale.setDefault(Locale.GERMAN);

        assertEquals("A0", Pitch.getName(Pitch.LOWEST_NOTE));
        assertEquals("C8", Pitch.getName(Pitch.HIGHEST_NOTE));

        // The two semitones English calls A# and B are called B and H in German
        assertEquals("B7", Pitch.getName(106));
        assertEquals("H7", Pitch.getName(107));
    }
}
