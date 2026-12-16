package name.ulbricht.synthesizer.view;

import java.text.NumberFormat;
import java.util.function.Function;

import javafx.animation.AnimationTimer;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TabPane;
import javafx.util.StringConverter;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.Instrument;

/// Implements the controller for the main view.
public final class MainViewController {

    /// Distance from the center within which the balance snaps to it.
    private static final double BALANCE_SNAP = 0.05;

    @FXML
    private MainViewModel viewModel;

    @FXML
    private Label instrumentLabel;
    @FXML
    private ChoiceBox<Instrument> instrumentChoiceBox;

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
        this.instrumentLabel.setLabelFor(this.instrumentChoiceBox);
        this.volumeLabel.setLabelFor(this.volumeSlider);
        this.balanceLabel.setLabelFor(this.balanceSlider);
        this.concertPitchLabel.setLabelFor(this.concertPitchChoiceBox);

        this.instrumentChoiceBox.setConverter(createConverter(Instrument::getKey));
        this.instrumentChoiceBox.valueProperty().bindBidirectional(this.viewModel.instrumentProperty());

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
        final var selected = this.viewTabPane.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        // The instrument sheet does not belong here, it redraws on a change of the instrument
        if (selected.getContent() instanceof CanvasView view && view != this.instrumentView) {
            view.refresh();
        }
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
