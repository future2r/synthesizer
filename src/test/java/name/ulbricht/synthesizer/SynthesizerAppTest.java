package name.ulbricht.synthesizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.control.Alert.AlertType;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.view.HeadlessToolkit;

/// Tests what the application does with the audio output at its start. No audio output is opened.
class SynthesizerAppTest {

    @Test
    void missingAudioOutputIsExplained() throws Exception {
        final var alert = HeadlessToolkit.call(() -> SynthesizerApp.startAudio(() -> {
            throw new IllegalStateException("Audio output is not available (expected by this test)");
        })).orElseThrow();

        assertEquals(AlertType.ERROR, alert.getAlertType());
        assertEquals(Messages.getString("error.audio.header"), alert.getHeaderText());
        assertEquals(Messages.getString("error.audio.text"), alert.getContentText());
    }

    @Test
    void availableAudioOutputNeedsNoMessage() {
        assertTrue(SynthesizerApp.startAudio(() -> {
        }).isEmpty());
    }
}
