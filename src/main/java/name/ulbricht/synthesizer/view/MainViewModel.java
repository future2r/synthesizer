package name.ulbricht.synthesizer.view;

import java.util.List;
import java.util.function.Function;
import java.util.prefs.Preferences;
import java.util.stream.Stream;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.ConcertPitch;
import name.ulbricht.synthesizer.audio.Instrument;
import name.ulbricht.synthesizer.audio.Pitch;
import name.ulbricht.synthesizer.audio.SpectrumSnapshot;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.WaveformBuffer;

/// Implements the model for the main view.
///
/// Owns the [Synthesizer], holds the settings as properties the view binds to, and turns the keys the
/// user plays into notes of the right frequency. The settings are read from the user preferences when the
/// view model is created and stored there when it is closed.
public final class MainViewModel {

    /// Time in seconds the waveform display covers.
    private static final double WINDOW_TIME = 0.020;

    /// Lowest frequency the keyboard can produce, which is its lowest key at the lowest concert pitch.
    ///
    /// Derived from the concert pitches rather than written down, so that adding a lower one cannot
    /// quietly leave the waveform display without enough samples to find its starting point.
    private static final double MIN_FREQUENCY = Pitch.toFrequency(Pitch.LOWEST_NOTE,
            Stream.of(ConcertPitch.values()).mapToDouble(ConcertPitch::getFrequency).min().orElseThrow());

    /// Node of the user preferences holding the settings.
    static final String NODE = "name/ulbricht/synthesizer";

    private static final String INSTRUMENT = "instrument";
    private static final String VOLUME = "volume";
    private static final String BALANCE = "balance";
    private static final String CONCERT_PITCH = "concertPitch";
    private static final String SHOW_KEY_LABELS = "showKeyLabels";

    private final Synthesizer synthesizer;
    private final Preferences preferences = Preferences.userRoot().node(NODE);

    private final ReadOnlyListWrapper<Instrument> instruments = new ReadOnlyListWrapper<>(this, "instruments",
            FXCollections.observableArrayList(Instrument.getAll()));
    private final ReadOnlyListWrapper<ConcertPitch> concertPitches = new ReadOnlyListWrapper<>(this, "concertPitches",
            FXCollections.observableArrayList(ConcertPitch.values()));

    private final ObjectProperty<Instrument> instrument = new SimpleObjectProperty<>(this, "instrument",
            AdditiveInstrument.SINE);
    private final DoubleProperty volume = new SimpleDoubleProperty(this, "volume", 0.3);
    private final DoubleProperty balance = new SimpleDoubleProperty(this, "balance", 0);
    private final ObjectProperty<ConcertPitch> concertPitch = new SimpleObjectProperty<>(this, "concertPitch",
            ConcertPitch.STANDARD);
    private final BooleanProperty showKeyLabels = new SimpleBooleanProperty(this, "showKeyLabels", true);

    /// Creates a new instance of the main view model with the stored settings.
    public MainViewModel() {
        // A public constructor without arguments is required, because the FXML loader creates the
        // view model itself
        this(new Synthesizer());
    }

    /// Creates a view model for the given synthesizer with the stored settings.
    ///
    /// @param synthesizer the synthesizer to control
    MainViewModel(final Synthesizer synthesizer) {
        this.synthesizer = synthesizer;

        loadSettings();

        this.instrument.addListener((_, _, newValue) -> this.synthesizer.setInstrument(newValue));
        this.volume.addListener((_, _, newValue) -> this.synthesizer.setVolume(newValue.doubleValue()));
        this.balance.addListener((_, _, newValue) -> this.synthesizer.setBalance(newValue.doubleValue()));

        this.synthesizer.setInstrument(getInstrument());
        this.synthesizer.setVolume(getVolume());
        this.synthesizer.setBalance(getBalance());
    }

    /// Opens the audio output and starts rendering.
    ///
    /// @throws IllegalStateException if the audio output is not available
    public void start() {
        this.synthesizer.start();
    }

    /// Stores the settings, stops all sound and releases the audio output.
    public void close() {
        storeSettings();
        this.synthesizer.close();
    }

    /// Reads the settings from the preferences. A value that is missing or makes no sense leaves the
    /// default in place.
    private void loadSettings() {
        setInstrument(find(getInstruments(), Instrument::getKey, INSTRUMENT, getInstrument()));
        setVolume(loadNumber(VOLUME, 0, 1, getVolume()));
        setBalance(loadNumber(BALANCE, -1, 1, getBalance()));
        setConcertPitch(find(getConcertPitches(), ConcertPitch::getKey, CONCERT_PITCH, getConcertPitch()));
        setShowKeyLabels(this.preferences.getBoolean(SHOW_KEY_LABELS, isShowKeyLabels()));
    }

    /// Writes the settings to the preferences.
    private void storeSettings() {
        this.preferences.put(INSTRUMENT, getInstrument().getKey());
        this.preferences.putDouble(VOLUME, getVolume());
        this.preferences.putDouble(BALANCE, getBalance());
        this.preferences.put(CONCERT_PITCH, getConcertPitch().getKey());
        this.preferences.putBoolean(SHOW_KEY_LABELS, isShowKeyLabels());
    }

    /// Finds the item whose key is stored in the preferences.
    ///
    /// @param <T>          the type of the items
    /// @param items        the items to choose from
    /// @param keyFunction  returns the key of an item
    /// @param name         the name of the setting
    /// @param defaultValue the item to use if the setting names none
    /// @return the item
    private <T> T find(final List<T> items, final Function<T, String> keyFunction, final String name,
            final T defaultValue) {
        final var key = this.preferences.get(name, "");
        return items.stream().filter(item -> keyFunction.apply(item).equals(key)).findFirst().orElse(defaultValue);
    }

    /// Reads a number from the preferences.
    ///
    /// @param name         the name of the setting
    /// @param min          the smallest value allowed
    /// @param max          the largest value allowed
    /// @param defaultValue the value to use if there is none or it is out of range
    /// @return the number
    private double loadNumber(final String name, final double min, final double max, final double defaultValue) {
        final var value = this.preferences.getDouble(name, defaultValue);
        return value >= min && value <= max ? value : defaultValue;
    }

    /// Starts the note of a key.
    ///
    /// The frequency is derived from the concert pitch at this moment. A concert pitch that is changed
    /// later therefore applies to the notes played from then on, while the notes still sounding keep
    /// the frequency they started with.
    ///
    /// @param midiNote the MIDI note number
    public void noteOn(final int midiNote) {
        this.synthesizer.noteOn(midiNote, Pitch.toFrequency(midiNote, getConcertPitch().getFrequency()));
    }

    /// Releases the note of a key.
    ///
    /// @param midiNote the MIDI note number
    public void noteOff(final int midiNote) {
        this.synthesizer.noteOff(midiNote);
    }

    /// {@return the number of frames the waveform display covers}
    public int getDisplayFrames() {
        return (int) Math.min(Math.round(WINDOW_TIME * Synthesizer.SAMPLE_RATE), WaveformBuffer.getCapacity());
    }

    /// {@return the number of frames to read for one picture of the waveform}
    ///
    /// Larger than [#getDisplayFrames()], because the display has to look back a full period of the
    /// lowest tone to find the point it starts drawing at.
    public int getSampleFrames() {
        // One extra frame, so a full period is always enclosed by two samples that can be compared
        final var lookBack = (int) Math.ceil(Synthesizer.SAMPLE_RATE / MIN_FREQUENCY) + 1;
        return Math.min(getDisplayFrames() + lookBack, WaveformBuffer.getCapacity());
    }

    /// Copies the most recently rendered samples into the given arrays, oldest first.
    ///
    /// @param left  receives the samples of the left channel
    /// @param right receives the samples of the right channel
    /// @return the number of frames copied
    public int readWaveform(final float[] left, final float[] right) {
        return this.synthesizer.getWaveform().read(left, right);
    }

    /// {@return the number of partials a picture of the spectrum can hold}
    public int getSpectrumCapacity() {
        return SpectrumSnapshot.getCapacity();
    }

    /// Copies the partials that currently sound into the given arrays.
    ///
    /// @param notes       receives the MIDI note numbers
    /// @param frequencies receives the frequencies in Hertz
    /// @param levels      receives the amplitudes from 0 to 1
    /// @return the number of partials copied
    public int readSpectrum(final int[] notes, final double[] frequencies, final double[] levels) {
        return this.synthesizer.getSpectrum().read(notes, frequencies, levels);
    }

    /// {@return the property for the selectable instruments}
    public ReadOnlyListProperty<Instrument> instrumentsProperty() {
        return this.instruments.getReadOnlyProperty();
    }

    /// {@return the selectable instruments}
    public ObservableList<Instrument> getInstruments() {
        return instrumentsProperty().get();
    }

    /// {@return the property for the selectable concert pitches}
    public ReadOnlyListProperty<ConcertPitch> concertPitchesProperty() {
        return this.concertPitches.getReadOnlyProperty();
    }

    /// {@return the selectable concert pitches}
    public ObservableList<ConcertPitch> getConcertPitches() {
        return concertPitchesProperty().get();
    }

    /// {@return the property for the instrument}
    public ObjectProperty<Instrument> instrumentProperty() {
        return this.instrument;
    }

    /// {@return the instrument the notes are played with}
    public Instrument getInstrument() {
        return instrumentProperty().get();
    }

    /// Sets the instrument the notes are played with.
    ///
    /// @param instrument the instrument
    public void setInstrument(final Instrument instrument) {
        instrumentProperty().set(instrument);
    }

    /// {@return the property for the volume}
    public DoubleProperty volumeProperty() {
        return this.volume;
    }

    /// {@return the volume from 0 for silence to 1 for full scale}
    public double getVolume() {
        return volumeProperty().get();
    }

    /// Sets the volume.
    ///
    /// @param volume the volume from 0 for silence to 1 for full scale
    public void setVolume(final double volume) {
        volumeProperty().set(volume);
    }

    /// {@return the property for the stereo position}
    public DoubleProperty balanceProperty() {
        return this.balance;
    }

    /// {@return the stereo position from -1 for fully left to 1 for fully right}
    public double getBalance() {
        return balanceProperty().get();
    }

    /// Sets the stereo position.
    ///
    /// @param balance the position from -1 for fully left to 1 for fully right
    public void setBalance(final double balance) {
        balanceProperty().set(balance);
    }

    /// {@return the property for the concert pitch}
    public ObjectProperty<ConcertPitch> concertPitchProperty() {
        return this.concertPitch;
    }

    /// {@return the concert pitch the keyboard is tuned to}
    public ConcertPitch getConcertPitch() {
        return concertPitchProperty().get();
    }

    /// Sets the concert pitch the keyboard is tuned to.
    ///
    /// @param concertPitch the concert pitch
    public void setConcertPitch(final ConcertPitch concertPitch) {
        concertPitchProperty().set(concertPitch);
    }

    /// {@return the property telling whether the keys carry the name of their note}
    public BooleanProperty showKeyLabelsProperty() {
        return this.showKeyLabels;
    }

    /// {@return whether the keys carry the name of their note}
    public boolean isShowKeyLabels() {
        return showKeyLabelsProperty().get();
    }

    /// Sets whether the keys carry the name of their note.
    ///
    /// @param showKeyLabels `true` to show the names
    public void setShowKeyLabels(final boolean showKeyLabels) {
        showKeyLabelsProperty().set(showKeyLabels);
    }
}
