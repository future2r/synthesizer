package name.ulbricht.synthesizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.MidiProgram;

/// Checks the translations. The files are read directly, because a resource bundle falls back to English
/// for a text that is missing in German and would hide the gap.
class MessagesTest {

    @Test
    void everyTextExistsInBothLanguages() throws IOException {
        final var english = load("messages.properties");
        final var german = load("messages_de.properties");

        assertEquals(english.stringPropertyNames(), german.stringPropertyNames());
        for (final var key : english.stringPropertyNames()) {
            assertFalse(english.getProperty(key).isBlank(), key);
            assertFalse(german.getProperty(key).isBlank(), key);
        }
    }

    @Test
    void everyInstrumentProgramAndConcertPitchHasAName() throws IOException {
        final var keys = load("messages.properties").stringPropertyNames();

        for (final var instrument : AdditiveInstrument.values()) {
            assertTrue(keys.contains(instrument.getKey()), instrument + " has no name");
        }
        for (final var program : MidiProgram.getAll()) {
            assertTrue(keys.contains(program.getKey()), program + " has no name");
        }
        for (final var concertPitch : ConcertPitch.values()) {
            assertTrue(keys.contains(concertPitch.getKey()), concertPitch + " has no name");
        }
    }

    @Test
    void everySettingHasItsOwnMnemonic() throws IOException {
        for (final var file : List.of("messages.properties", "messages_de.properties")) {
            final var texts = load(file);
            final var mnemonics = new HashSet<Character>();
            for (final var key : texts.stringPropertyNames()) {
                final var text = texts.getProperty(key);
                final var position = text.indexOf('_');
                if (position >= 0) {
                    assertTrue(mnemonics.add(Character.toUpperCase(text.charAt(position + 1))), file + ": " + text);
                }
            }
            assertEquals(7, mnemonics.size(), file);
        }
    }

    private static Properties load(final String name) throws IOException {
        final var properties = new Properties();
        try (var reader = new InputStreamReader(Messages.class.getResourceAsStream("i18n/" + name),
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
