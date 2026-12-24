package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.List;
import java.util.function.Function;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.util.Duration;
import javafx.util.StringConverter;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.MidiProgram;

/// Implements the controller for the main view.
public final class MainViewController {

    /// Distance from the center within which the balance snaps to it.
    private static final double BALANCE_SNAP = 0.05;

    /// Time the display of the sound source has to rest before the source is switched.
    private static final Duration SOUND_SOURCE_DELAY = Duration.millis(600);

    @FXML
    private MainViewModel viewModel;

    @FXML
    private Label soundSourceLabel;
    @FXML
    private SelectionDisplay<SoundSource> soundSourceDisplay;

    @FXML
    private Label instrumentLabel;
    @FXML
    private SelectionDisplay<Instrument> instrumentDisplay;
    @FXML
    private SelectionDisplay<MidiProgram> midiProgramDisplay;

    @FXML
    private Label volumeLabel;
    @FXML
    private Knob volumeKnob;

    @FXML
    private Label balanceLabel;
    @FXML
    private Knob balanceKnob;

    @FXML
    private Label concertPitchLabel;
    @FXML
    private Knob concertPitchKnob;

    @FXML
    private CheckBox showKeyLabelsCheckBox;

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

    /// Switches the sound source once its display has come to rest.
    ///
    /// Stepping through the sources passes devices nobody wants to play. Opening each of them would take its
    /// time, and one that cannot be opened would block the way to the ones behind it.
    private final PauseTransition soundSourceDelay = new PauseTransition(SOUND_SOURCE_DELAY);

    /// Redraws the views once per pulse of the scene.
    ///
    /// An animation timer rather than a timer of its own, because it runs on the user interface thread
    /// in step with the frames the scene is drawn in. The other direction, having the audio thread push
    /// its data, would mean allocating in the render loop and could stall it.
    private final AnimationTimer redrawTimer = new AnimationTimer() {

        @Override
        public void handle(final long now) {
            redrawViews();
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
        this.soundSourceLabel.setLabelFor(this.soundSourceDisplay);
        this.volumeLabel.setLabelFor(this.volumeKnob);
        this.balanceLabel.setLabelFor(this.balanceKnob);
        this.concertPitchLabel.setLabelFor(this.concertPitchKnob);

        this.soundSourceDisplay.setItems(this.viewModel.getSoundSources(), createSoundSourceConverter());
        connectSoundSource();

        this.instrumentDisplay.setItems(this.viewModel.getInstruments(), createConverter(Instrument::getKey));
        this.instrumentDisplay.getValueFactory().valueProperty()
                .bindBidirectional(this.viewModel.instrumentProperty());

        this.midiProgramDisplay.setItems(this.viewModel.getMidiPrograms(), createMidiProgramConverter());
        this.midiProgramDisplay.getValueFactory().valueProperty()
                .bindBidirectional(this.viewModel.midiProgramProperty());

        // The instrument label serves the instruments of the synthesizer and the programs of a MIDI
        // device, whichever of the two is shown
        final var midi = this.viewModel.midiProperty();
        this.instrumentDisplay.visibleProperty().bind(midi.not());
        this.midiProgramDisplay.visibleProperty().bind(midi);
        this.instrumentLabel.labelForProperty().bind(midi.map(isMidi -> isMidi
                ? this.midiProgramDisplay
                : this.instrumentDisplay));

        // While a MIDI device plays, there is nothing to watch: the screens stay dark except for a hint
        this.spectrumView.visibleProperty().bind(midi.not());
        this.scopeView.visibleProperty().bind(midi.not());
        this.instrumentView.visibleProperty().bind(midi.not());
        this.midiHintLabel.visibleProperty().bind(midi);

        this.viewModel.setOnMidiFailure(this::reportMidiFailure);

        connectConcertPitch();

        this.volumeKnob.setLabelFormatter(createVolumeFormatter());
        this.volumeKnob.valueProperty().bindBidirectional(this.viewModel.volumeProperty());

        this.balanceKnob.setLabelFormatter(createBalanceFormatter());
        this.balanceKnob.valueProperty().bindBidirectional(this.viewModel.balanceProperty());

        // Pull the balance to the exact center once it comes close, because hitting a single value of
        // a continuous knob by hand is a matter of luck
        this.balanceKnob.valueProperty().addListener((_, _, newValue) -> {
            final var balance = newValue.doubleValue();
            if (balance != 0 && Math.abs(balance) < BALANCE_SNAP) {
                this.balanceKnob.setValue(0);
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

    /// Connects the display of the sound source, which takes effect only once it has come to rest.
    private void connectSoundSource() {
        final var displayed = this.soundSourceDisplay.getValueFactory().valueProperty();
        final var selected = this.viewModel.soundSourceProperty();

        displayed.set(selected.get());
        displayed.addListener(_ -> this.soundSourceDelay.playFromStart());
        this.soundSourceDelay.setOnFinished(_ -> selected.set(displayed.get()));

        selected.addListener((_, _, newValue) -> {
            displayed.set(newValue);
            this.soundSourceDelay.stop();
        });
    }

    /// Connects the knob of the concert pitch, a rotary switch with one position per concert pitch.
    private void connectConcertPitch() {
        final var concertPitches = this.viewModel.getConcertPitches();
        final var selected = this.viewModel.concertPitchProperty();
        final var position = this.concertPitchKnob.valueProperty();

        this.concertPitchKnob.setMax(concertPitches.size() - 1.0);
        this.concertPitchKnob.setLabelFormatter(createConcertPitchFormatter(concertPitches));

        position.set(concertPitches.indexOf(selected.get()));
        position.addListener((_, _, newValue) -> selected.set(concertPitches.get(
                (int) Math.round(newValue.doubleValue()))));
        selected.addListener((_, _, newValue) -> position.set(concertPitches.indexOf(newValue)));

        // The value of the knob is only the number of its position, so a screen reader is told the name
        final var converter = createConverter(ConcertPitch::getKey);
        this.concertPitchKnob.accessibleHelpProperty().bind(selected.map(converter::toString));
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
        this.soundSourceDelay.stop();

        this.keyboardView.releaseAllNotes();

        // The display may be ahead of the sound source, and what it shows is what the user has chosen
        this.viewModel.close(this.soundSourceDisplay.getValue());
    }

    /// Redraws the views that show something moving.
    private void redrawViews() {
        // While a MIDI device plays, the views are hidden and would show nothing anyway
        if (this.viewModel.isMidi()) {
            return;
        }

        // The instrument sheet does not belong here, it redraws on a change of the instrument
        this.spectrumView.refresh();
        this.scopeView.refresh();
    }

    /// Tells the user that a MIDI device cannot be played and goes back to the additive synthesizer.
    ///
    /// The selection is changed later rather than at once, because the display that selected the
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
                // The display is not editable, so it never converts a text back into an item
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
                // The display is not editable, so it never converts a text back into an item
                return null;
            }
        };
    }

    /// Creates a converter that shows a position of the concert pitch knob as a frequency.
    ///
    /// @param concertPitches the concert pitches in the order of the positions
    /// @return the converter
    private static StringConverter<Double> createConcertPitchFormatter(final List<ConcertPitch> concertPitches) {
        return new StringConverter<>() {

            @Override
            public String toString(final Double value) {
                return "%.0f".formatted(concertPitches.get((int) Math.round(value)).getFrequency());
            }

            @Override
            public Double fromString(final String text) {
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
