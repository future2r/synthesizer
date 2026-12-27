package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.List;
import java.util.function.Function;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.MidiProgram;

/// Implements the controller for the main view.
public final class MainViewController {

    /// Distance from the center within which the balance snaps to it.
    private static final double BALANCE_SNAP = 0.05;

    /// Time the wheel of the sound source has to rest before the source is switched.
    private static final Duration SOUND_SOURCE_DELAY = Duration.millis(600);

    /// Key that switches the full screen.
    private static final KeyCodeCombination FULL_SCREEN_KEY = new KeyCodeCombination(KeyCode.F11);

    @FXML
    private MainViewModel viewModel;

    @FXML
    private Label soundSourceLabel;
    @FXML
    private EndlessWheel soundSourceWheel;

    @FXML
    private TextDisplay selectionDisplay;

    @FXML
    private Label instrumentLabel;
    @FXML
    private EndlessWheel instrumentWheel;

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
    private Label showKeyLabelsLabel;
    @FXML
    private PushSwitch showKeyLabelsSwitch;

    @FXML
    private Label fullScreenLabel;
    @FXML
    private PushSwitch fullScreenSwitch;

    @FXML
    private SpectrumView spectrumView;
    @FXML
    private ScopeView scopeView;
    @FXML
    private InstrumentView instrumentView;
    @FXML
    private NoteHistoryView noteHistoryView;
    @FXML
    private NotationView notationView;
    @FXML
    private MidiChannelView midiChannelView;

    @FXML
    private KeyboardView keyboardView;

    /// The sound source shown on the display, ahead of the one of the view model while the wheel is turned.
    private final ObjectProperty<SoundSource> displayedSoundSource = new SimpleObjectProperty<>(this,
            "displayedSoundSource");

    /// Switches the sound source once its wheel has come to rest.
    ///
    /// Turning the wheel through the sources passes devices nobody wants to play. Opening each of them would take its
    /// time, and one that cannot be opened would block the way to the ones behind it.
    private final PauseTransition soundSourceDelay = new PauseTransition(SOUND_SOURCE_DELAY);

    /// Whether the key of the full screen is held.
    private boolean fullScreenKeyDown;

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
        assignLabels();

        connectSoundSource();
        connectInstrument();
        connectConcertPitch();
        connectVolume();
        connectBalance();
        this.showKeyLabelsSwitch.selectedProperty().bindBidirectional(this.viewModel.showKeyLabelsProperty());

        this.keyboardView.setOnNoteOn(this.viewModel::noteOn);
        this.keyboardView.setOnNoteOff(this.viewModel::noteOff);
        this.viewModel.setOnMidiFailure(this::reportMidiFailure);

        connectSynthesizerViews();
        connectMidiViews();
        this.redrawTimer.start();
    }

    /// Assigns each label to the control below it.
    ///
    /// This cannot be done in the FXML file, because a reference there may only point at an element that has
    /// already been read, and the label is read before the control it describes.
    private void assignLabels() {
        this.soundSourceLabel.setLabelFor(this.soundSourceWheel);
        this.instrumentLabel.setLabelFor(this.instrumentWheel);
        this.volumeLabel.setLabelFor(this.volumeKnob);
        this.balanceLabel.setLabelFor(this.balanceKnob);
        this.concertPitchLabel.setLabelFor(this.concertPitchKnob);
        this.showKeyLabelsLabel.setLabelFor(this.showKeyLabelsSwitch);
        this.fullScreenLabel.setLabelFor(this.fullScreenSwitch);
    }

    /// Connects the wheel of the sound source, which takes effect only once it has come to rest.
    private void connectSoundSource() {
        final var displayed = this.displayedSoundSource;
        final var selected = this.viewModel.soundSourceProperty();

        displayed.set(selected.get());
        displayed.addListener(_ -> this.soundSourceDelay.playFromStart());
        this.soundSourceDelay.setOnFinished(_ -> selected.set(displayed.get()));

        selected.addListener((_, _, newValue) -> {
            displayed.set(newValue);
            this.soundSourceDelay.stop();
        });

        this.soundSourceWheel.setOnTurned(steps -> displayed.set(
                step(this.viewModel.getSoundSources(), displayed.get(), steps)));

        final var text = displayed.map(MainViewController::toText);
        this.selectionDisplay.upperTextProperty().bind(text);
        this.soundSourceWheel.valueTextProperty().bind(text);
    }

    /// Connects the wheel of the instrument, which selects an instrument of the additive synthesizer or a
    /// program of a MIDI device, depending on the sound source.
    private void connectInstrument() {
        final var midi = this.viewModel.midiProperty();
        final var instrument = this.viewModel.instrumentProperty();
        final var program = this.viewModel.midiProgramProperty();

        this.instrumentWheel.setOnTurned(steps -> {
            // The display may already show another sound source, and that is the one the user means
            this.viewModel.setSoundSource(this.displayedSoundSource.get());
            if (midi.get()) {
                program.set(step(this.viewModel.getMidiPrograms(), program.get(), steps));
            } else {
                instrument.set(step(this.viewModel.getInstruments(), instrument.get(), steps));
            }
        });

        // The programs would take more than five turns, while all instruments fit into a single one
        this.instrumentWheel.acceleratedProperty().bind(midi);

        final var text = Bindings.createStringBinding(() -> midi.get()
                ? toText(program.get())
                : toText(this.viewModel.getInstruments().indexOf(instrument.get()), instrument.get()),
                midi, instrument, program);
        this.selectionDisplay.lowerTextProperty().bind(text);
        this.instrumentWheel.valueTextProperty().bind(text);
    }

    /// Connects the knob of the concert pitch, a rotary switch with one position per concert pitch.
    private void connectConcertPitch() {
        final var concertPitches = this.viewModel.getConcertPitches();
        final var selected = this.viewModel.concertPitchProperty();
        final var position = this.concertPitchKnob.valueProperty();

        this.concertPitchKnob.setMax(concertPitches.size() - 1.0);
        this.concertPitchKnob.setLabelFormatter(createFormatter(
                value -> "%.0f".formatted(getItemAt(concertPitches, value).getFrequency())));
        this.concertPitchKnob.setNameFormatter(createFormatter(
                value -> Messages.getString(getItemAt(concertPitches, value).getKey())));

        position.set(concertPitches.indexOf(selected.get()));
        position.addListener((_, _, newValue) -> selected.set(getItemAt(concertPitches, newValue.doubleValue())));
        selected.addListener((_, _, newValue) -> position.set(concertPitches.indexOf(newValue)));

        // The value of the knob is only the number of its position, so a screen reader is told its meaning
        this.concertPitchKnob.accessibleHelpProperty().bind(selected.map(pitch -> "%.0f Hz, %s".formatted(
                pitch.getFrequency(), Messages.getString(pitch.getKey()))));
    }

    /// Connects the knob of the volume.
    private void connectVolume() {
        this.volumeKnob.setLabelFormatter(createFormatter(NumberFormat.getPercentInstance()::format));
        this.volumeKnob.valueProperty().bindBidirectional(this.viewModel.volumeProperty());
    }

    /// Connects the knob of the balance.
    private void connectBalance() {
        this.balanceKnob.setLabelFormatter(createFormatter(MainViewController::toBalanceText));
        this.balanceKnob.valueProperty().bindBidirectional(this.viewModel.balanceProperty());

        // Pull the balance to the exact center once it comes close, because hitting a single value of
        // a continuous knob by hand is a matter of luck
        this.balanceKnob.valueProperty().addListener((_, _, newValue) -> {
            final var balance = newValue.doubleValue();
            if (balance != 0 && Math.abs(balance) < BALANCE_SNAP) {
                this.balanceKnob.setValue(0);
            }
        });
    }

    /// Connects the views that show the sound of the additive synthesizer.
    private void connectSynthesizerViews() {
        final var additive = this.viewModel.midiProperty().not();
        this.spectrumView.visibleProperty().bind(additive);
        this.scopeView.visibleProperty().bind(additive);
        this.instrumentView.visibleProperty().bind(additive);

        this.spectrumView.setViewModel(this.viewModel);
        this.scopeView.setViewModel(this.viewModel);

        // The instrument sheet shows no movement, so it is drawn when its subject changes rather than
        // once per frame
        this.instrumentView.setInstrument(this.viewModel.getInstrument());
        this.viewModel.instrumentProperty().addListener((_, _, newValue) -> this.instrumentView
                .setInstrument(newValue));
    }

    /// Connects the views that show what is played on a MIDI device and sent to it, because its sound cannot be
    /// watched.
    private void connectMidiViews() {
        final var midi = this.viewModel.midiProperty();
        this.noteHistoryView.visibleProperty().bind(midi);
        this.notationView.visibleProperty().bind(midi);
        this.midiChannelView.visibleProperty().bind(midi);

        this.noteHistoryView.setViewModel(this.viewModel);
        this.notationView.setViewModel(this.viewModel);
        this.midiChannelView.setViewModel(this.viewModel);
    }

    /// Connects the switch of the full screen with the window, which F11 switches as well.
    ///
    /// The window decides about the state, because the Escape key and the system can end the full screen, too.
    ///
    /// @param stage the window, which must have its scene
    public void connectStage(final Stage stage) {
        final var selected = this.fullScreenSwitch.selectedProperty();
        selected.set(stage.isFullScreen());
        selected.addListener((_, _, newValue) -> stage.setFullScreen(newValue));
        stage.fullScreenProperty().addListener((_, _, newValue) -> selected.set(newValue));

        // The switch stays in sight and lit, so nobody has to be told how to get out
        stage.setFullScreenExitHint("");

        connectFullScreenKey(stage.getScene());
    }

    /// Lets the key of the full screen press its switch.
    ///
    /// Not an accelerator, because that would switch again with every repetition of a key that is held.
    ///
    /// @param scene the scene that receives the key
    private void connectFullScreenKey(final Scene scene) {
        scene.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (FULL_SCREEN_KEY.match(event)) {
                if (!this.fullScreenKeyDown) {
                    this.fullScreenKeyDown = true;
                    this.fullScreenSwitch.fire();
                }
                event.consume();
            }
        });
        scene.addEventHandler(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == FULL_SCREEN_KEY.getCode()) {
                this.fullScreenKeyDown = false;
            }
        });
        // Another window that takes over also takes the release of the key
        WindowFocus.onLost(this.fullScreenSwitch, () -> this.fullScreenKeyDown = false);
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
        this.viewModel.close(this.displayedSoundSource.get());
    }

    /// Redraws the views that show something moving.
    private void redrawViews() {
        // Only the views of the selected sound source are visible
        if (this.viewModel.isMidi()) {
            this.noteHistoryView.refresh();
            this.notationView.refresh();
            return;
        }

        // The instrument sheet does not belong here, it redraws on a change of the instrument
        this.spectrumView.refresh();
        this.scopeView.refresh();
    }

    /// Tells the user that a MIDI device cannot be played and goes back to the additive synthesizer.
    ///
    /// The selection is changed later rather than at once, because the property that selected the
    /// device may still be in the middle of passing its value on.
    ///
    /// @param deviceName the name of the device
    private void reportMidiFailure(final String deviceName) {
        Platform.runLater(() -> this.viewModel.setSoundSource(SoundSource.ADDITIVE));

        final var alert = new Alert(AlertType.WARNING,
                Messages.getString("error.midi.text").formatted(deviceName));
        alert.setTitle(Messages.getString("application.title"));
        alert.setHeaderText(Messages.getString("error.midi.header"));
        // Without an owner it could end up behind the window in full screen and block it unseen. At the start of the
        // application there is no window yet.
        final var scene = this.keyboardView.getScene();
        if (scene != null) {
            alert.initOwner(scene.getWindow());
        }
        alert.show();
    }

    /// Returns the item a number of steps away from another one. After the last item follows the first one again.
    ///
    /// @param <T>     the type of the items
    /// @param items   the items
    /// @param current the item to start from
    /// @param steps   the number of steps, negative to go back
    /// @return the item
    private static <T> T step(final List<T> items, final T current, final int steps) {
        return items.get(Math.floorMod(items.indexOf(current) + steps, items.size()));
    }

    /// Returns the text shown for a sound source: the localized name of the additive synthesizer, or the name
    /// the system gives a MIDI device.
    ///
    /// @param source the sound source
    /// @return the text
    private static String toText(final SoundSource source) {
        return switch (source) {
            case SoundSource.Additive _ -> Messages.getString("soundSource.additive");
            case SoundSource.Midi(var output) -> Messages.getString("soundSource.midi").formatted(output.getName());
        };
    }

    /// Returns the text shown for an instrument.
    ///
    /// @param index      the position of the instrument
    /// @param instrument the instrument
    /// @return the text
    private static String toText(final int index, final Instrument instrument) {
        return "%02d %s".formatted(index + 1, Messages.getString(instrument.getKey()));
    }

    /// Returns the text shown for a General MIDI program, with the number the standard gives it.
    ///
    /// @param program the program
    /// @return the text
    private static String toText(final MidiProgram program) {
        // The standard counts from 1, the messages from 0
        return "%03d %s".formatted(program.number() + 1, Messages.getString(program.getKey()));
    }

    /// Returns the text shown for a balance: the two ends and the center.
    ///
    /// @param balance the balance from -1 to 1
    /// @return the text
    private static String toBalanceText(final double balance) {
        if (balance < 0) {
            return Messages.getString("settings.balance.left");
        }
        if (balance > 0) {
            return Messages.getString("settings.balance.right");
        }
        return Messages.getString("settings.balance.center");
    }

    /// Returns the item at a position of a rotary switch.
    ///
    /// @param <T>      the type of the items
    /// @param items    the items in the order of the positions
    /// @param position the value of the knob
    /// @return the item
    private static <T> T getItemAt(final List<T> items, final double position) {
        return items.get((int) Math.round(position));
    }

    /// Creates a converter that shows the value of a knob as a text. The text is never converted back.
    ///
    /// @param textFunction returns the text of a value
    /// @return the converter
    private static StringConverter<Double> createFormatter(final Function<Double, String> textFunction) {
        return new StringConverter<>() {

            @Override
            public String toString(final Double value) {
                return textFunction.apply(value);
            }

            @Override
            public Double fromString(final String text) {
                return null;
            }
        };
    }
}
