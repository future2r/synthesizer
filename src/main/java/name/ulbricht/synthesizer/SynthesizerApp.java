package name.ulbricht.synthesizer;

import java.lang.System.Logger.Level;
import java.util.Optional;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import name.ulbricht.synthesizer.view.MainView;
import name.ulbricht.synthesizer.view.MainViewController;

/// JavaFX application class of the Synthesizer: shows the primary stage and releases the audio output
/// when the application stops.
public final class SynthesizerApp extends Application {

    private MainViewController controller;

    /// Creates the application; called by the JavaFX launcher.
    public SynthesizerApp() {
    }

    /// Starts the application by loading the main view, opening the audio output and showing the primary
    /// stage. Without an audio output it only says so and exits.
    @Override
    public void start(final Stage primaryStage) throws Exception {
        final var fxmlLoader = MainView.load();

        final Region root = fxmlLoader.getRoot();
        this.controller = fxmlLoader.getController();

        final var failure = startAudio(this.controller::start);
        if (failure.isPresent()) {
            failure.get().showAndWait();
            Platform.exit();
            return;
        }

        final var scene = new Scene(root);

        primaryStage.setScene(scene);
        primaryStage.setTitle(Messages.getString("application.title"));
        AppIcons.apply(primaryStage);
        this.controller.connectStage(primaryStage);
        primaryStage.show();

        // Keep the window from being made so narrow that the keys can no longer be hit. The size is
        // taken after the window is shown, because only then is the width of its border known.
        primaryStage.setMinWidth(primaryStage.getWidth() - scene.getWidth() + root.minWidth(-1));
        primaryStage.setMinHeight(primaryStage.getHeight() - scene.getHeight() + root.minHeight(-1));
    }

    /// Starts the audio output.
    ///
    /// @param start starts the audio output, fails with an [IllegalStateException] if there is none
    /// @return the message to show to the user if the audio output is not available, else empty
    static Optional<Alert> startAudio(final Runnable start) {
        try {
            start.run();
            return Optional.empty();
        } catch (final IllegalStateException ex) {
            System.getLogger(SynthesizerApp.class.getName()).log(Level.ERROR, ex.getMessage(), ex);

            final var alert = new Alert(AlertType.ERROR, Messages.getString("error.audio.text"));
            alert.setTitle(Messages.getString("application.title"));
            alert.setHeaderText(Messages.getString("error.audio.header"));
            return Optional.of(alert);
        }
    }

    /// Stores the settings, stops all sound and releases the audio output.
    @Override
    public void stop() {
        if (this.controller != null) {
            this.controller.close();
        }
    }
}
