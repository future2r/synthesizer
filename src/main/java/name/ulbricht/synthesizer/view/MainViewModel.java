package name.ulbricht.synthesizer.view;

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
import name.ulbricht.synthesizer.audio.Synthesizer;

/// Implements the model for the main view.
///
/// Owns the [Synthesizer], holds the settings as properties the view binds to, and turns the keys the
/// user plays into notes of the right frequency.
public final class MainViewModel {

    private final Synthesizer synthesizer = new Synthesizer();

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

    /// Creates a new instance of the main view model and opens the audio output.
    public MainViewModel() {
        // A public constructor without arguments is required, because the FXML loader creates the
        // view model itself

        this.instrument.addListener((_, _, newValue) -> this.synthesizer.setInstrument(newValue));
        this.volume.addListener((_, _, newValue) -> this.synthesizer.setVolume(newValue.doubleValue()));
        this.balance.addListener((_, _, newValue) -> this.synthesizer.setBalance(newValue.doubleValue()));

        this.synthesizer.setInstrument(getInstrument());
        this.synthesizer.setVolume(getVolume());
        this.synthesizer.setBalance(getBalance());
        this.synthesizer.start();
    }

    /// Stops all sound and releases the audio output.
    public void close() {
        this.synthesizer.close();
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
