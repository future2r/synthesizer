package name.ulbricht.synthesizer.view;

import java.io.IOException;

import javafx.fxml.FXMLLoader;
import name.ulbricht.synthesizer.Messages;

/// Utility class for the main view.
public final class MainView {

    /// Prevents instantiation of this utility class.
    private MainView() {
        // Nothing to do
    }

    /// Loads the main view from the FXML file.
    ///
    /// Returns the loader rather than the root node, because the application needs the controller as
    /// well: the view model holds the audio output and has to be closed in an orderly fashion.
    ///
    /// @return the loader holding the root node and the controller
    /// @throws IOException if the FXML file cannot be loaded
    public static FXMLLoader load() throws IOException {
        final var fxmlLoader = new FXMLLoader(MainView.class.getResource("MainView.fxml"), Messages.getBundle());
        fxmlLoader.load();

        return fxmlLoader;
    }
}
