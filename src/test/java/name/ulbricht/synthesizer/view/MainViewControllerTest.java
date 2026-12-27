package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.InMemoryPreferencesFactory;
import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.MidiProgram;
import name.ulbricht.synthesizer.audio.RecordingMidiDevice;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

/// Tests that the controls, the keyboard and the views are connected. The synthesizer is never started, so
/// nothing is played.
class MainViewControllerTest {

    /// Time in milliseconds the animation timer is given to draw a picture.
    private static final long REDRAW_TIME = 10_000;

    private final Synthesizer synthesizer = new Synthesizer();
    private final MidiOutput midiOutput = new MidiOutput(new RecordingMidiDevice("Test synthesizer"));
    private FXMLLoader loader;
    private MainViewModel viewModel;

    @BeforeEach
    void loadView() throws Exception {
        InMemoryPreferencesFactory.reset();
        this.loader = HeadlessToolkit.call(() -> {
            final var view = MainViewLoading.load(this.synthesizer, List.of(this.midiOutput));
            final Parent root = view.getRoot();
            new Scene(root);
            root.applyCss();
            root.layout();
            return view;
        });
        this.viewModel = get("viewModel");
    }

    @AfterEach
    void closeView() throws Exception {
        HeadlessToolkit.run(() -> this.loader.<MainViewController>getController().close());
    }

    @Test
    void clickedKeyPlaysItsNoteUntilItIsReleased() throws Exception {
        mouse(MouseEvent.MOUSE_PRESSED, true);
        assertTrue(renderAndCountPartials() > 0);

        mouse(MouseEvent.MOUSE_RELEASED, false);
        assertEquals(0, renderAndCountPartials());
    }

    @Test
    void closingReleasesTheKeys() throws Exception {
        mouse(MouseEvent.MOUSE_PRESSED, true);
        assertTrue(renderAndCountPartials() > 0);

        closeView();
        assertEquals(0, renderAndCountPartials());
    }

    @Test
    void choicesAndSwitchSetTheViewModel() throws Exception {
        final EndlessWheel instruments = get("instrumentWheel");
        final Knob concertPitch = get("concertPitchKnob");
        final PushSwitch showKeyLabels = get("showKeyLabelsSwitch");
        final KeyboardView keyboard = get("keyboardView");
        assertTrue(keyboard.isShowLabels());

        HeadlessToolkit.run(() -> {
            this.viewModel.setInstrument(AdditiveInstrument.HARPSICHORD);
            key(instruments, KeyCode.UP);
            concertPitch.setValue(0);
            showKeyLabels.setSelected(false);
        });

        assertEquals(AdditiveInstrument.PIANO, this.viewModel.getInstrument());
        assertEquals(ConcertPitch.BAROQUE, this.viewModel.getConcertPitch());
        assertFalse(this.viewModel.isShowKeyLabels());
        assertFalse(keyboard.isShowLabels());
    }

    @Test
    void additiveSynthesizerShowsItsInstrumentAndViews() throws Exception {
        final EndlessWheel instruments = get("instrumentWheel");
        setInstrument(AdditiveInstrument.SINE);

        assertDisplay(Messages.getString("soundSource.additive"), "01 " + Messages.getString("instrument.sine"));
        assertViewsOfAdditiveSynthesizer();
        assertFalse(instruments.isAccelerated());
    }

    @Test
    void midiDeviceShowsAtOnceButIsSelectedOnlyOnceTheWheelRests() throws Exception {
        final EndlessWheel sources = get("soundSourceWheel");
        setInstrument(AdditiveInstrument.SINE);

        HeadlessToolkit.run(() -> {
            key(sources, KeyCode.UP);
            assertEquals(SoundSource.ADDITIVE, this.viewModel.getSoundSource());
        });
        assertDisplay(Messages.getString("soundSource.midi").formatted("Test synthesizer"),
                "01 " + Messages.getString("instrument.sine"));
        waitForSoundSource(new SoundSource.Midi(this.midiOutput));
    }

    @Test
    void midiDeviceReplacesInstrumentsAndViews() throws Exception {
        final EndlessWheel instruments = get("instrumentWheel");
        setInstrument(AdditiveInstrument.SINE);
        turnToNextSoundSource(new SoundSource.Midi(this.midiOutput));

        HeadlessToolkit.run(() -> {
            this.viewModel.setMidiProgram(new MidiProgram(39));
            key(instruments, KeyCode.UP);
        });

        assertEquals(new MidiProgram(40), this.viewModel.getMidiProgram());
        assertEquals(AdditiveInstrument.SINE, this.viewModel.getInstrument());
        // The standard counts the programs from 1
        assertDisplay(Messages.getString("soundSource.midi").formatted("Test synthesizer"),
                "041 " + Messages.getString("midiProgram.40"));
        assertViewsOfMidiDevice();
        assertTrue(instruments.isAccelerated());
    }

    @Test
    void additiveSynthesizerReturnsAfterTheLastDevice() throws Exception {
        setInstrument(AdditiveInstrument.SINE);
        turnToNextSoundSource(new SoundSource.Midi(this.midiOutput));
        turnToNextSoundSource(SoundSource.ADDITIVE);

        assertDisplay(Messages.getString("soundSource.additive"), "01 " + Messages.getString("instrument.sine"));
        assertViewsOfAdditiveSynthesizer();
    }

    @Test
    void midiViewsAreRedrawn() throws Exception {
        final Node channel = get("midiChannelView");
        HeadlessToolkit.run(() -> this.viewModel.setSoundSource(new SoundSource.Midi(this.midiOutput)));

        assertRedrawn(get("noteHistoryView"), 69);
        assertRedrawn(get("notationView"), 72);

        // Every setting changes the picture at once
        final var settings = List.<Runnable>of(() -> this.viewModel.setMidiProgram(new MidiProgram(1)),
                () -> this.viewModel.setVolume(0.9), () -> this.viewModel.setBalance(-1),
                () -> this.viewModel.setConcertPitch(ConcertPitch.BAROQUE));
        for (final var setting : settings) {
            final var before = snapshot(channel);
            HeadlessToolkit.run(() -> setting.run());
            assertFalse(isSame(before, snapshot(channel)));
        }
    }

    @Test
    void firstInstrumentFollowsTheLastOne() throws Exception {
        final EndlessWheel instruments = get("instrumentWheel");
        final var all = Instrument.getAll();

        HeadlessToolkit.run(() -> {
            this.viewModel.setInstrument(all.getFirst());
            key(instruments, KeyCode.DOWN);
            assertEquals(all.getLast(), this.viewModel.getInstrument());
            key(instruments, KeyCode.UP);
            assertEquals(all.getFirst(), this.viewModel.getInstrument());
        });
    }

    @Test
    void controlsFitIntoTheSmallestWindow() throws Exception {
        final var defaultLocale = Locale.getDefault();
        try {
            for (final var locale : List.of(Locale.ENGLISH, Locale.GERMAN)) {
                Locale.setDefault(locale);
                HeadlessToolkit.run(() -> assertControlsFitIntoTheSmallestWindow(locale));
            }
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    private static void assertControlsFitIntoTheSmallestWindow(final Locale locale) throws IOException {
        final var view = MainViewLoading.load(new Synthesizer());
        final Region root = view.getRoot();
        new Scene(new Group(root));
        root.applyCss();
        root.layout();
        final var width = root.minWidth(-1);
        root.resize(width, root.minHeight(-1));
        root.layout();

        assertTrue(width >= 1060);
        for (final var control : root.lookup(".controls").getParent().lookupAll(".controls > *")) {
            final var bounds = control.localToScene(control.getLayoutBounds());
            assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= width, locale + ": " + control);
            assertTrue(bounds.getWidth() >= control.minWidth(-1), locale + ": " + control);
        }
        view.<MainViewController>getController().close();
    }

    @Test
    void wideWindowKeepsTheSelectionLeftAndTheKnobsRight() throws Exception {
        final Region root = this.loader.getRoot();
        HeadlessToolkit.run(() -> {
            root.resize(1920, 1000);
            root.layout();
        });

        final var wheel = sceneBounds("soundSourceWheel");
        final var instrument = sceneBounds("instrumentWheel");
        final var volume = sceneBounds("volumeKnob");
        final var fullScreen = sceneBounds("fullScreenSwitch");
        assertTrue(wheel.getMinX() < 60, "wheel: " + wheel);
        assertTrue(instrument.getMaxX() < 960, "instrument: " + instrument);
        assertTrue(volume.getMinX() > 960, "volume: " + volume);
        assertTrue(fullScreen.getMaxX() > 1860, "switch: " + fullScreen);
    }

    private Bounds sceneBounds(final String name) {
        final Node node = get(name);
        return node.localToScene(node.getLayoutBounds());
    }

    @Test
    void knobsTurnInSmallSteps() throws Exception {
        final Knob volume = get("volumeKnob");
        final Knob balance = get("balanceKnob");

        HeadlessToolkit.run(() -> {
            volume.increment();
            balance.decrement();
        });

        assertEquals(0.35, this.viewModel.getVolume(), 1e-9);
        assertEquals(-0.1, this.viewModel.getBalance(), 1e-9);
    }

    @Test
    void knobsNameTheirValues() {
        final Knob volume = get("volumeKnob");
        final Knob balance = get("balanceKnob");

        assertEquals(NumberFormat.getPercentInstance().format(0.25), volume.getLabelFormatter().toString(0.25));
        assertEquals(Messages.getString("settings.balance.left"), balance.getLabelFormatter().toString(-1.0));
        assertEquals(Messages.getString("settings.balance.center"), balance.getLabelFormatter().toString(0.0));
        assertEquals(Messages.getString("settings.balance.right"), balance.getLabelFormatter().toString(1.0));
    }

    @Test
    void labelsLeadToTheirControls() {
        for (final var name : List.of("soundSource", "instrument")) {
            assertEquals(this.<Node>get(name + "Wheel"), this.<Label>get(name + "Label").getLabelFor());
        }
        for (final var name : List.of("volume", "balance", "concertPitch")) {
            assertEquals(this.<Node>get(name + "Knob"), this.<Label>get(name + "Label").getLabelFor());
        }
        for (final var name : List.of("showKeyLabels", "fullScreen")) {
            assertEquals(this.<Node>get(name + "Switch"), this.<Label>get(name + "Label").getLabelFor());
        }
    }

    @Test
    void warningAboutAMidiDeviceBelongsToTheWindow() throws Exception {
        HeadlessToolkit.run(() -> {
            final var busy = new MidiOutput(new RecordingMidiDevice("Busy", false));
            final var view = MainViewLoading.load(new Synthesizer(), List.of(busy));
            final var model = (MainViewModel) view.getNamespace().get("viewModel");
            final var stage = new Stage();
            stage.setScene(new Scene(view.getRoot()));
            stage.show();
            try {
                model.startMidi();
                model.setSoundSource(new SoundSource.Midi(busy));

                final var warnings = Window.getWindows().stream().filter(Stage.class::isInstance)
                        .map(Stage.class::cast).filter(window -> window.getOwner() == stage).toList();
                assertEquals(1, warnings.size());
                warnings.getFirst().close();
            } finally {
                view.<MainViewController>getController().close();
                stage.close();
            }
        });
    }

    @Test
    void switchAndWindowAgreeOnTheFullScreen() throws Exception {
        final PushSwitch fullScreen = get("fullScreenSwitch");
        HeadlessToolkit.run(() -> {
            final var stage = new Stage();
            stage.setScene(fullScreen.getScene());
            this.loader.<MainViewController>getController().connectStage(stage);
            stage.show();
            try {
                assertFalse(fullScreen.isSelected());
                fullScreen.fire();
                assertTrue(stage.isFullScreen());

                // The way the Escape key takes
                stage.setFullScreen(false);
                assertFalse(fullScreen.isSelected());

                key(fullScreen, KeyCode.F11);
                assertTrue(stage.isFullScreen());
                // A key that is held repeats itself
                key(fullScreen, KeyCode.F11);
                assertTrue(stage.isFullScreen());

                Event.fireEvent(fullScreen, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.F11, false, false,
                        false, false));
                key(fullScreen, KeyCode.F11);
                assertFalse(stage.isFullScreen());
                assertFalse(fullScreen.isSelected());
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void balanceSnapsToTheCenter() throws Exception {
        final Knob balance = get("balanceKnob");

        HeadlessToolkit.run(() -> {
            balance.setValue(0.06);
            assertEquals(0.06, this.viewModel.getBalance());

            balance.setValue(0.04);
            assertEquals(0, balance.getValue());
            assertEquals(0, this.viewModel.getBalance());
        });
    }

    @Test
    void partialsAndWaveformAreRedrawn() throws Exception {
        assertRedrawn(get("spectrumView"), 60);
        assertRedrawn(get("scopeView"), 69);
    }

    @Test
    void instrumentViewFollowsTheInstrument() throws Exception {
        final InstrumentView view = get("instrumentView");
        final var sine = snapshot(view);

        setInstrument(AdditiveInstrument.PIANO);
        assertFalse(isSame(sine, snapshot(view)));

        // The instrument set at the start has been shown from the beginning
        setInstrument(AdditiveInstrument.SINE);
        assertTrue(isSame(sine, snapshot(view)));
    }

    @Test
    void soundSourceIsSwitchedOnlyOnceItsWheelRests() throws Exception {
        final EndlessWheel sources = get("soundSourceWheel");

        // Passing the device and returning to the synthesizer never selects the device
        final var selected = new ArrayList<SoundSource>();
        HeadlessToolkit.run(() -> {
            this.viewModel.soundSourceProperty().addListener((_, _, newValue) -> selected.add(newValue));
            key(sources, KeyCode.UP);
            key(sources, KeyCode.UP);
        });
        Thread.sleep(1000);
        assertEquals(List.of(), HeadlessToolkit.call(() -> List.copyOf(selected)));
    }

    @Test
    void soundSourceSetInTheViewModelShowsAtOnce() throws Exception {
        HeadlessToolkit.run(() -> this.viewModel.setSoundSource(new SoundSource.Midi(this.midiOutput)));
        assertEquals(Messages.getString("soundSource.midi").formatted("Test synthesizer"), getUpperText());
    }

    @Test
    void instrumentWheelTurnsTheDisplayedSoundSourceAtOnce() throws Exception {
        final EndlessWheel sources = get("soundSourceWheel");
        final EndlessWheel instruments = get("instrumentWheel");
        final var midi = new SoundSource.Midi(this.midiOutput);

        HeadlessToolkit.run(() -> {
            this.viewModel.setInstrument(AdditiveInstrument.PIANO);
            this.viewModel.setMidiProgram(new MidiProgram(39));
            key(sources, KeyCode.UP);
            key(instruments, KeyCode.UP);
            assertEquals(midi, this.viewModel.getSoundSource());
            assertEquals(new MidiProgram(40), this.viewModel.getMidiProgram());
            assertEquals(AdditiveInstrument.PIANO, this.viewModel.getInstrument());
            assertEquals("041 " + Messages.getString("midiProgram.40"), instruments.getValueText());
            assertEquals(Messages.getString("soundSource.midi").formatted("Test synthesizer"),
                    sources.getValueText());
        });
    }

    @Test
    void closingStoresTheDisplayedSoundSourceWithoutSelectingIt() throws Exception {
        final EndlessWheel sources = get("soundSourceWheel");
        final var midi = new SoundSource.Midi(this.midiOutput);

        HeadlessToolkit.run(() -> {
            key(sources, KeyCode.UP);
            this.loader.<MainViewController>getController().close();
        });

        assertEquals(SoundSource.ADDITIVE, this.viewModel.getSoundSource());
        final var next = new MainViewModel(new Synthesizer(), List.of(this.midiOutput));
        assertEquals(midi, next.getSoundSource());
    }

    @Test
    void concertPitchKnobHasOnePositionPerPitch() throws Exception {
        final Knob knob = get("concertPitchKnob");
        assertEquals("440", knob.getLabelFormatter().toString(knob.getValue()));
        assertEquals(Messages.getString("concertPitch.standard"),
                knob.getNameFormatter().toString(knob.getValue()));

        HeadlessToolkit.run(() -> knob.increment());
        assertEquals(ConcertPitch.ORCHESTRA, this.viewModel.getConcertPitch());
        assertEquals("442 Hz, " + Messages.getString(ConcertPitch.ORCHESTRA.getKey()), knob.getAccessibleHelp());

        HeadlessToolkit.run(() -> this.viewModel.setConcertPitch(ConcertPitch.BAROQUE));
        assertEquals(0, knob.getValue());
    }

    /// Turns the wheel of the sound source by one step and waits for the source to be selected.
    private void turnToNextSoundSource(final SoundSource expected) throws Exception {
        final EndlessWheel sources = get("soundSourceWheel");
        HeadlessToolkit.run(() -> key(sources, KeyCode.UP));
        waitForSoundSource(expected);
    }

    /// Waits for the sound source to follow its display.
    private void waitForSoundSource(final SoundSource source) throws Exception {
        final var deadline = System.currentTimeMillis() + REDRAW_TIME;
        while (!source.equals(HeadlessToolkit.call(this.viewModel::getSoundSource))) {
            assertTrue(System.currentTimeMillis() < deadline, "the sound source is not switched");
            Thread.sleep(10);
        }
    }

    private void assertViewsOfAdditiveSynthesizer() {
        assertTrue(this.<Node>get("scopeView").isVisible());
        assertTrue(midiViews().stream().noneMatch(Node::isVisible));
    }

    private void assertViewsOfMidiDevice() {
        assertFalse(this.<Node>get("scopeView").isVisible());
        assertTrue(midiViews().stream().allMatch(Node::isVisible));
    }

    private List<Node> midiViews() {
        return List.of(get("noteHistoryView"), get("notationView"), get("midiChannelView"));
    }

    private void assertDisplay(final String upperText, final String lowerText) throws Exception {
        assertEquals(upperText, getUpperText());
        assertEquals(lowerText, HeadlessToolkit.call(() -> this.<TextDisplay>get("selectionDisplay")
                .lowerTextProperty().get()));
    }

    private String getUpperText() throws Exception {
        return HeadlessToolkit.call(() -> this.<TextDisplay>get("selectionDisplay").upperTextProperty().get());
    }

    /// Presses a key while a node has the focus.
    private static void key(final Node node, final KeyCode code) {
        Event.fireEvent(node, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    /// Plays a note and waits for a view to show it without being asked to.
    private void assertRedrawn(final Node view, final int note) throws Exception {
        final var before = snapshot(view);
        HeadlessToolkit.run(() -> this.viewModel.noteOn(note));
        SynthesizerRendering.render(this.synthesizer, 0.1);

        final var deadline = System.currentTimeMillis() + REDRAW_TIME;
        while (isSame(before, snapshot(view))) {
            assertTrue(System.currentTimeMillis() < deadline, view + " is not redrawn");
            Thread.sleep(10);
        }
    }

    private void setInstrument(final Instrument instrument) throws Exception {
        HeadlessToolkit.run(() -> this.viewModel.setInstrument(instrument));
    }

    private static Image snapshot(final Node node) throws Exception {
        return HeadlessToolkit.call(() -> {
            // The traces brighten what is behind them, so they would not show on a white background
            final var parameters = new SnapshotParameters();
            parameters.setFill(Color.BLACK);
            return node.snapshot(parameters, null);
        });
    }

    private static boolean isSame(final Image first, final Image second) {
        assertEquals(first.getWidth(), second.getWidth());
        assertEquals(first.getHeight(), second.getHeight());
        for (var y = 0; y < first.getHeight(); y++) {
            for (var x = 0; x < first.getWidth(); x++) {
                if (first.getPixelReader().getArgb(x, y) != second.getPixelReader().getArgb(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    /// Returns an element of the main view by its `fx:id`.
    @SuppressWarnings("unchecked")
    private <T> T get(final String id) {
        return (T) this.loader.getNamespace().get(id);
    }

    /// Sends a mouse event to the lowest white key.
    private void mouse(final EventType<MouseEvent> type, final boolean down) throws Exception {
        final KeyboardView keyboard = get("keyboardView");
        HeadlessToolkit.run(() -> {
            final var position = keyboard.localToScene(5, keyboard.getHeight() - 5);
            Event.fireEvent(keyboard, new MouseEvent(type, position.getX(), position.getY(), position.getX(),
                    position.getY(), MouseButton.PRIMARY, 1, false, false, false, false, down, false, false, false,
                    false, true, new PickResult(keyboard, position.getX(), position.getY())));
        });
    }

    private int renderAndCountPartials() {
        SynthesizerRendering.render(this.synthesizer, 0.3);
        final var capacity = this.viewModel.getSpectrumCapacity();
        return this.viewModel.readSpectrum(new int[capacity], new double[capacity], new double[capacity]);
    }
}
