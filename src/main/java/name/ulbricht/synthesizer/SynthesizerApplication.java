package name.ulbricht.synthesizer;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import name.ulbricht.synthesizer.view.MainView;
import name.ulbricht.synthesizer.view.MainViewController;

/// Entry point of the Synthesizer application.
public final class SynthesizerApplication extends Application {

    private MainViewController controller;

    /// Launches the application.
    ///
    /// @param args the command-line arguments
    public static void main(String[] args) {
        launch(args);
    }

    /// Starts the application by loading the main view and showing the primary stage.
    @Override
    public void start(final Stage primaryStage) throws Exception {
        final var fxmlLoader = MainView.load();

        final Region root = fxmlLoader.getRoot();
        this.controller = fxmlLoader.getController();

        final var scene = new Scene(root);

        primaryStage.setScene(scene);
        primaryStage.setTitle(Messages.getString("application.title"));
        primaryStage.show();

        // Keep the window from being made so narrow that the keys can no longer be hit. The size is
        // taken after the window is shown, because only then is the width of its border known.
        primaryStage.setMinWidth(primaryStage.getWidth() - scene.getWidth() + root.minWidth(-1));
        primaryStage.setMinHeight(primaryStage.getHeight() - scene.getHeight() + root.minHeight(-1));
    }

    /// Stops all sound and releases the audio output.
    @Override
    public void stop() {
        if (this.controller != null)
            this.controller.close();
    }
}
