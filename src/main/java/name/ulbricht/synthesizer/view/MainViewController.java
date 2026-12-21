package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.function.Function;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TabPane;
import javafx.util.StringConverter;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.MidiProgram;

/// Implements the controller for the main view.
public final class MainViewController {

    /// Distance from the center within which the balance snaps to it.
    private static final double BALANCE_SNAP = 0.05;

    @FXML
    private MainViewModel viewModel;

    @FXML
    private Label soundSourceLabel;
    @FXML
    private ChoiceBox<SoundSource> soundSourceChoiceBox;

    @FXML
    private Label instrumentLabel;
    @FXML
    private ChoiceBox<Instrument> instrumentChoiceBox;
    @FXML
    private ComboBox<MidiProgram> midiProgramComboBox;

    @FXML
    private Label volumeLabel;
    @FXML
    private Slider volumeSlider;

    @FXML
    private Label balanceLabel;
    @FXML
    private Slider balanceSlider;

    @FXML
    private Label concertPitchLabel;
    @FXML
    private ChoiceBox<ConcertPitch> concertPitchChoiceBox;

    @FXML
    private CheckBox showKeyLabelsCheckBox;

    @FXML
    private TabPane viewTabPane;
    @FXML
    private SpectrumView spectrumView;
    @FXML
    private ScopeView scopeView;
    @FXML
    private InstrumentView instrumentView;
    @FXML
    private Label midiHintLabel;

    @FXML
    private KeyboardView keyboardView;

    /// Redraws the visible view once per pulse of the scene.
    ///
    /// An animation timer rather than a timer of its own, because it runs on the user interface thread
    /// in step with the frames the scene is drawn in. The other direction, having the audio thread push
    /// its data, would mean allocating in the render loop and could stall it.
    private final AnimationTimer redrawTimer = new AnimationTimer() {

        @Override
        public void handle(final long now) {
            redrawVisibleView();
        }
    };

    /// Creates a new instance of the main view controller.
    public MainViewController() {
        // A public no-arg constructor is required for the FXML loader
        // Implicit generation risks API instability when introducing more constructors
    }

    /// Called after the FXML fields have been injected.
    @FXML
    private void initialize() {
        // Each label belongs to the control below it. The assignment cannot be made in the FXML file,
        // because a reference there may only point at an element that has already been read, and the
        // label is read before the control it describes.
        this.soundSourceLabel.setLabelFor(this.soundSourceChoiceBox);
        this.volumeLabel.setLabelFor(this.volumeSlider);
        this.balanceLabel.setLabelFor(this.balanceSlider);
        this.concertPitchLabel.setLabelFor(this.concertPitchChoiceBox);

        this.soundSourceChoiceBox.setConverter(createSoundSourceConverter());
        this.soundSourceChoiceBox.valueProperty().bindBidirectional(this.viewModel.soundSourceProperty());

        this.instrumentChoiceBox.setConverter(createConverter(Instrument::getKey));
        this.instrumentChoiceBox.valueProperty().bindBidirectional(this.viewModel.instrumentProperty());

        this.midiProgramComboBox.setConverter(createMidiProgramConverter());
        this.midiProgramComboBox.valueProperty().bindBidirectional(this.viewModel.midiProgramProperty());

        // The instrument label serves the instruments of the synthesizer and the programs of a MIDI
        // device, whichever of the two is shown
        final var midi = this.viewModel.midiProperty();
        this.instrumentChoiceBox.visibleProperty().bind(midi.not());
        this.instrumentChoiceBox.managedProperty().bind(midi.not());
        this.midiProgramComboBox.visibleProperty().bind(midi);
        this.midiProgramComboBox.managedProperty().bind(midi);
        this.instrumentLabel.labelForProperty().bind(midi.map(isMidi -> isMidi
                ? this.midiProgramComboBox
                : this.instrumentChoiceBox));

        this.viewTabPane.visibleProperty().bind(midi.not());
        this.midiHintLabel.visibleProperty().bind(midi);

        this.viewModel.setOnMidiFailure(this::reportMidiFailure);

        this.concertPitchChoiceBox.setConverter(createConverter(ConcertPitch::getKey));
        this.concertPitchChoiceBox.valueProperty().bindBidirectional(this.viewModel.concertPitchProperty());

        this.volumeSlider.setLabelFormatter(createVolumeFormatter());
        this.volumeSlider.valueProperty().bindBidirectional(this.viewModel.volumeProperty());

        this.balanceSlider.setLabelFormatter(createBalanceFormatter());
        this.balanceSlider.valueProperty().bindBidirectional(this.viewModel.balanceProperty());

        // Pull the balance to the exact center once it comes close, because hitting a single value of
        // a continuous slider by hand is a matter of luck
        this.balanceSlider.valueProperty().addListener((_, _, newValue) -> {
            final var balance = newValue.doubleValue();
            if (balance != 0 && Math.abs(balance) < BALANCE_SNAP) {
                this.balanceSlider.setValue(0);
            }
        });

        this.showKeyLabelsCheckBox.selectedProperty().bindBidirectional(this.viewModel.showKeyLabelsProperty());

        this.keyboardView.setOnNoteOn(this.viewModel::noteOn);
        this.keyboardView.setOnNoteOff(this.viewModel::noteOff);

        this.spectrumView.setViewModel(this.viewModel);
        this.scopeView.setViewModel(this.viewModel);

        // The instrument sheet shows no movement, so it is drawn when its subject changes rather than
        // once per frame
        this.instrumentView.setInstrument(this.viewModel.getInstrument());
        this.viewModel.instrumentProperty().addListener((_, _, newValue) -> this.instrumentView
                .setInstrument(newValue));

        this.redrawTimer.start();
    }

    /// Opens the audio output and starts rendering.
    ///
    /// @throws IllegalStateException if the audio output is not available
    public void start() {
        this.viewModel.start();
    }

    /// Stores the settings, stops all sound and releases the audio output.
    public void close() {
        this.redrawTimer.stop();

        this.keyboardView.releaseAllNotes();
        this.viewModel.close();
    }

    /// Redraws the view of the selected card, and only that one.
    private void redrawVisibleView() {
        // While a MIDI device plays, the views are hidden and would show nothing anyway
        final var selected = this.viewTabPane.getSelectionModel().getSelectedItem();
        if (selected == null || !this.viewTabPane.isVisible()) {
            return;
        }

        // The instrument sheet does not belong here, it redraws on a change of the instrument
        if (selected.getContent() instanceof CanvasView view && view != this.instrumentView) {
            view.refresh();
        }
    }

    /// Tells the user that a MIDI device cannot be played and goes back to the additive synthesizer.
    ///
    /// The selection is changed later rather than at once, because the choice box that selected the
    /// device may still be in the middle of passing its value on.
    ///
    /// @param deviceName the name of the device
    private void reportMidiFailure(final String deviceName) {
        Platform.runLater(() -> this.viewModel.setSoundSource(SoundSource.ADDITIVE));

        final var alert = new Alert(AlertType.WARNING,
                Messages.getString("error.midi.text").formatted(deviceName));
        alert.setTitle(Messages.getString("application.title"));
        alert.setHeaderText(Messages.getString("error.midi.header"));
        alert.show();
    }

    /// {@return a converter that shows the additive synthesizer under its localized name and a MIDI
    /// device under the name the system gives it}
    private static StringConverter<SoundSource> createSoundSourceConverter() {
        return new StringConverter<>() {

            @Override
            public String toString(final SoundSource source) {
                return switch (source) {
                    case null -> "";
                    case SoundSource.Additive _ -> Messages.getString("soundSource.additive");
                    case SoundSource.Midi(var output) -> Messages.getString("soundSource.midi")
                            .formatted(output.getName());
                };
            }

            @Override
            public SoundSource fromString(final String text) {
                return null;
            }
        };
    }

    /// {@return a converter that shows a General MIDI program with the number the standard gives it}
    private static StringConverter<MidiProgram> createMidiProgramConverter() {
        return new StringConverter<>() {

            @Override
            public String toString(final MidiProgram program) {
                // The standard counts from 1, the messages from 0
                return program != null
                        ? (program.number() + 1) + " " + Messages.getString(program.getKey())
                        : "";
            }

            @Override
            public MidiProgram fromString(final String text) {
                // The combo box is not editable, so it never converts a text back into an item
                return null;
            }
        };
    }

    /// Creates a converter that shows an item under its localized name.
    ///
    /// @param <T>         the type of the items
    /// @param keyFunction returns the key of the name of an item in the resource bundle
    /// @return the converter
    private static <T> StringConverter<T> createConverter(final Function<T, String> keyFunction) {
        return new StringConverter<>() {

            @Override
            public String toString(final T item) {
                return item != null ? Messages.getString(keyFunction.apply(item)) : "";
            }

            @Override
            public T fromString(final String text) {
                // A choice box never converts a text back into an item
                return null;
            }
        };
    }

    /// {@return a converter that shows the volume as a percentage}
    private static StringConverter<Double> createVolumeFormatter() {
        return new StringConverter<>() {

            private final NumberFormat format = NumberFormat.getPercentInstance();

            @Override
            public String toString(final Double value) {
                return this.format.format(value);
            }

            @Override
            public Double fromString(final String text) {
                return null;
            }
        };
    }

    /// {@return a converter that shows the two ends and the center of the balance}
    private static StringConverter<Double> createBalanceFormatter() {
        return new StringConverter<>() {

            @Override
            public String toString(final Double value) {
                if (value < 0) {
                    return Messages.getString("settings.balance.left");
                }
                if (value > 0) {
                    return Messages.getString("settings.balance.right");
                }
                return Messages.getString("settings.balance.center");
            }

            @Override
            public Double fromString(final String text) {
                return null;
            }
        };
    }
}
