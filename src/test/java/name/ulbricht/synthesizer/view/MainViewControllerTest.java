package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.NumberFormat;
import java.util.List;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;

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
        HeadlessToolkit.call(() -> {
            this.loader.<MainViewController>getController().close();
            return null;
        });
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
    void choicesAndCheckBoxSetTheViewModel() throws Exception {
        final ChoiceBox<Instrument> instruments = get("instrumentChoiceBox");
        final ChoiceBox<ConcertPitch> concertPitches = get("concertPitchChoiceBox");
        final CheckBox showKeyLabels = get("showKeyLabelsCheckBox");
        final KeyboardView keyboard = get("keyboardView");
        assertEquals(Instrument.getAll(), instruments.getItems());
        assertTrue(keyboard.isShowLabels());

        HeadlessToolkit.call(() -> {
            instruments.setValue(AdditiveInstrument.PIANO);
            concertPitches.setValue(ConcertPitch.BAROQUE);
            showKeyLabels.setSelected(false);
            return null;
        });

        assertEquals(AdditiveInstrument.PIANO, this.viewModel.getInstrument());
        assertEquals(ConcertPitch.BAROQUE, this.viewModel.getConcertPitch());
        assertFalse(this.viewModel.isShowKeyLabels());
        assertFalse(keyboard.isShowLabels());
    }

    @Test
    void midiDeviceReplacesInstrumentsAndViews() throws Exception {
        final ChoiceBox<SoundSource> sources = get("soundSourceChoiceBox");
        final ChoiceBox<Instrument> instruments = get("instrumentChoiceBox");
        final ComboBox<MidiProgram> programs = get("midiProgramComboBox");
        final Label instrumentLabel = get("instrumentLabel");
        final TabPane views = get("viewTabPane");
        final Label hint = get("midiHintLabel");
        final var midi = new SoundSource.Midi(this.midiOutput);

        assertEquals(List.of(SoundSource.ADDITIVE, midi), sources.getItems());
        assertEquals(Messages.getString("soundSource.additive"), sources.getConverter().toString(SoundSource.ADDITIVE));
        assertEquals(Messages.getString("soundSource.midi").formatted("Test synthesizer"),
                sources.getConverter().toString(midi));
        assertTrue(instruments.isVisible());
        assertFalse(programs.isVisible());
        assertTrue(views.isVisible());
        assertFalse(hint.isVisible());

        HeadlessToolkit.call(() -> {
            sources.setValue(midi);
            programs.setValue(new MidiProgram(40));
            return null;
        });

        assertEquals(midi, this.viewModel.getSoundSource());
        assertEquals(new MidiProgram(40), this.viewModel.getMidiProgram());
        assertFalse(instruments.isVisible());
        assertFalse(instruments.isManaged());
        assertTrue(programs.isVisible());
        assertEquals(programs, instrumentLabel.getLabelFor());
        assertFalse(views.isVisible());
        assertTrue(hint.isVisible());

        // The standard counts the programs from 1
        assertEquals("41 " + Messages.getString("midiProgram.40"),
                programs.getConverter().toString(new MidiProgram(40)));

        HeadlessToolkit.call(() -> {
            sources.setValue(SoundSource.ADDITIVE);
            return null;
        });
        assertTrue(instruments.isVisible());
        assertEquals(instruments, instrumentLabel.getLabelFor());
        assertTrue(views.isVisible());
    }

    @Test
    void arrowKeysMoveTheSlidersInSmallSteps() throws Exception {
        final Slider volume = get("volumeSlider");
        final Slider balance = get("balanceSlider");

        // Slider.increment() and decrement() are what the arrow keys call
        HeadlessToolkit.call(() -> {
            volume.increment();
            balance.decrement();
            return null;
        });

        assertEquals(0.35, this.viewModel.getVolume(), 1e-9);
        assertEquals(-0.1, this.viewModel.getBalance(), 1e-9);
    }

    @Test
    void slidersNameTheirValues() {
        final Slider volume = get("volumeSlider");
        final Slider balance = get("balanceSlider");

        assertEquals(NumberFormat.getPercentInstance().format(0.25), volume.getLabelFormatter().toString(0.25));
        assertEquals(Messages.getString("settings.balance.left"), balance.getLabelFormatter().toString(-1.0));
        assertEquals(Messages.getString("settings.balance.center"), balance.getLabelFormatter().toString(0.0));
        assertEquals(Messages.getString("settings.balance.right"), balance.getLabelFormatter().toString(1.0));
    }

    @Test
    void labelsLeadToTheirControls() {
        for (final var name : List.of("soundSource", "instrument", "concertPitch")) {
            assertEquals(this.<Node>get(name + "ChoiceBox"), this.<Label>get(name + "Label").getLabelFor());
        }
        for (final var name : List.of("volume", "balance")) {
            assertEquals(this.<Node>get(name + "Slider"), this.<Label>get(name + "Label").getLabelFor());
        }
    }

    @Test
    void balanceSnapsToTheCenter() throws Exception {
        final Slider balance = get("balanceSlider");

        HeadlessToolkit.call(() -> {
            balance.setValue(0.06);
            assertEquals(0.06, this.viewModel.getBalance());

            balance.setValue(0.04);
            assertEquals(0, balance.getValue());
            assertEquals(0, this.viewModel.getBalance());
            return null;
        });
    }

    @Test
    void partialsAndWaveformAreRedrawn() throws Exception {
        assertRedrawn(0, get("spectrumView"), 60);
        assertRedrawn(1, get("scopeView"), 69);
    }

    @Test
    void instrumentViewFollowsTheInstrument() throws Exception {
        final InstrumentView view = get("instrumentView");
        selectTab(2);
        final var sine = snapshot(view);

        setInstrument(AdditiveInstrument.PIANO);
        assertFalse(isSame(sine, snapshot(view)));

        // The instrument set at the start has been shown from the beginning
        setInstrument(AdditiveInstrument.SINE);
        assertTrue(isSame(sine, snapshot(view)));
    }

    /// Plays a note and waits for a view to show it without being asked to.
    private void assertRedrawn(final int tab, final Node view, final int note) throws Exception {
        selectTab(tab);
        final var before = snapshot(view);
        this.viewModel.noteOn(note);
        SynthesizerRendering.render(this.synthesizer, 0.1);

        final var deadline = System.currentTimeMillis() + REDRAW_TIME;
        while (isSame(before, snapshot(view))) {
            assertTrue(System.currentTimeMillis() < deadline, "tab " + tab + " is not redrawn");
            Thread.sleep(10);
        }
    }

    private void setInstrument(final Instrument instrument) throws Exception {
        HeadlessToolkit.call(() -> {
            this.viewModel.setInstrument(instrument);
            return null;
        });
    }

    private void selectTab(final int index) throws Exception {
        final TabPane tabs = get("viewTabPane");
        HeadlessToolkit.call(() -> {
            tabs.getSelectionModel().select(index);
            tabs.applyCss();
            tabs.layout();
            return null;
        });
    }

    private static Image snapshot(final Node node) throws Exception {
        return HeadlessToolkit.call(() -> node.snapshot(null, null));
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
        HeadlessToolkit.call(() -> {
            final var position = keyboard.localToScene(5, keyboard.getHeight() - 5);
            Event.fireEvent(keyboard, new MouseEvent(type, position.getX(), position.getY(), position.getX(),
                    position.getY(), MouseButton.PRIMARY, 1, false, false, false, false, down, false, false, false,
                    false, true, new PickResult(keyboard, position.getX(), position.getY())));
            return null;
        });
    }

    private int renderAndCountPartials() {
        SynthesizerRendering.render(this.synthesizer, 0.3);
        final var capacity = this.viewModel.getSpectrumCapacity();
        return this.viewModel.readSpectrum(new int[capacity], new double[capacity], new double[capacity]);
    }
}
