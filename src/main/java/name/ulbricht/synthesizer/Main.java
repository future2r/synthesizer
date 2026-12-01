package name.ulbricht.synthesizer;

import javafx.application.Application;

/// Entry point of the Synthesizer application.
public final class Main {

    private Main() {
    }

    /// Launches the JavaFX application.
    ///
    /// @param args the command-line arguments, passed on to JavaFX
    public static void main(final String[] args) {
        Application.launch(SynthesizerApp.class, args);
    }
}
