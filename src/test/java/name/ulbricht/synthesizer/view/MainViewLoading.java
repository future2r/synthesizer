package name.ulbricht.synthesizer.view;

import java.io.IOException;
import java.util.List;

import javafx.fxml.FXMLLoader;
import javafx.fxml.JavaFXBuilderFactory;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.Synthesizer;

/// Loads the main view with a synthesizer that is not started, so that nothing is played.
final class MainViewLoading {

    private MainViewLoading() {
    }

    /// Loads the main view without any MIDI device to choose from.
    ///
    /// @param synthesizer the synthesizer the view model controls, not started
    /// @return the loader holding the root node and the controller
    /// @throws IOException if the FXML file cannot be loaded
    static FXMLLoader load(final Synthesizer synthesizer) throws IOException {
        return load(synthesizer, List.of());
    }

    /// Loads the main view.
    ///
    /// @param synthesizer the synthesizer the view model controls, not started
    /// @param midiOutputs the MIDI devices to choose from, not open
    /// @return the loader holding the root node and the controller
    /// @throws IOException if the FXML file cannot be loaded
    static FXMLLoader load(final Synthesizer synthesizer, final List<MidiOutput> midiOutputs) throws IOException {
        final var loader = new FXMLLoader(MainView.class.getResource("MainView.fxml"), Messages.getBundle());
        final var builders = new JavaFXBuilderFactory();
        loader.setBuilderFactory(type -> type == MainViewModel.class
                ? () -> new MainViewModel(synthesizer, midiOutputs)
                : builders.getBuilder(type));
        loader.load();
        return loader;
    }
}
