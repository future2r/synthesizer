package name.ulbricht.synthesizer.view;

import java.lang.System.Logger.Level;
import java.util.BitSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.prefs.Preferences;
import java.util.stream.Stream;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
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
import name.ulbricht.synthesizer.audio.MidiOutput;
import name.ulbricht.synthesizer.audio.MidiProgram;
import name.ulbricht.synthesizer.audio.Partial;
import name.ulbricht.synthesizer.audio.Pitch;
import name.ulbricht.synthesizer.audio.SpectrumSnapshot;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.WaveformBuffer;

/// Implements the model for the main view.
///
/// Owns the [Synthesizer] and the [MidiOutput]s, holds the settings as properties the view binds to, and
/// turns the keys the user plays into notes of the right frequency. The settings are read from the user
/// preferences when the view model is created and stored there when it is closed.
///
/// The keys are played either by the additive synthesizer or by a MIDI device, which the sound source
/// selects. The synthesizer keeps running while a MIDI device plays, it just has no notes then; that way
/// switching back needs no audio output to be opened again.
public final class MainViewModel {

    /// Lowest frequency the keyboard can produce, which is its lowest key at the lowest concert pitch.
    ///
    /// Derived from the concert pitches rather than written down, so that adding a lower one cannot
    /// quietly leave the waveform display without enough samples to find its starting point.
    private static final double MIN_FREQUENCY = Pitch.toFrequency(Pitch.LOWEST_NOTE,
            Stream.of(ConcertPitch.values()).mapToDouble(ConcertPitch::getFrequency).min().orElseThrow());

    /// Lowest ratio of a partial to the fundamental of its note.
    private static final double MIN_RATIO = Instrument.getAll().stream()
            .flatMap(instrument -> instrument.getPartials().stream()).mapToDouble(Partial::ratio).min().orElseThrow();

    /// Time in seconds the waveform display covers at most.
    private static final double MAX_WINDOW_TIME = 0.200;

    /// Node of the user preferences holding the settings.
    static final String NODE = "name/ulbricht/synthesizer";

    private static final String SOUND_SOURCE = "soundSource";
    private static final String INSTRUMENT = "instrument";
    private static final String MIDI_PROGRAM = "midiProgram";
    private static final String VOLUME = "volume";
    private static final String BALANCE = "balance";
    private static final String CONCERT_PITCH = "concertPitch";
    private static final String SHOW_KEY_LABELS = "showKeyLabels";

    private final Synthesizer synthesizer;
    private final List<MidiOutput> midiOutputs;
    private final Preferences preferences = Preferences.userRoot().node(NODE);

    /// The keys held down, so that switching the sound source can release their notes where they sound.
    private final BitSet heldNotes = new BitSet();

    /// The notes played on a MIDI device.
    private final NoteHistory noteHistory = new NoteHistory();

    private final int[] soundingNotes = new int[SpectrumSnapshot.getCapacity()];
    private final double[] soundingFrequencies = new double[SpectrumSnapshot.getCapacity()];
    private final double[] soundingLevels = new double[SpectrumSnapshot.getCapacity()];

    /// Whether [#start()] has been called, after which a selected MIDI device is opened at once.
    private boolean started;

    /// Called with the name of a MIDI device that could not be opened.
    private Consumer<String> onMidiFailure = _ -> { };

    private final ReadOnlyListWrapper<SoundSource> soundSources = new ReadOnlyListWrapper<>(this, "soundSources",
            FXCollections.observableArrayList());
    private final ReadOnlyListWrapper<MidiProgram> midiPrograms = new ReadOnlyListWrapper<>(this, "midiPrograms",
            FXCollections.observableArrayList(MidiProgram.getAll()));

    private final ReadOnlyListWrapper<Instrument> instruments = new ReadOnlyListWrapper<>(this, "instruments",
            FXCollections.observableArrayList(Instrument.getAll()));
    private final ReadOnlyListWrapper<ConcertPitch> concertPitches = new ReadOnlyListWrapper<>(this, "concertPitches",
            FXCollections.observableArrayList(ConcertPitch.values()));

    private final ObjectProperty<SoundSource> soundSource = new SimpleObjectProperty<>(this, "soundSource",
            SoundSource.ADDITIVE);
    private final ReadOnlyBooleanWrapper midi = new ReadOnlyBooleanWrapper(this, "midi");
    private final ObjectProperty<Instrument> instrument = new SimpleObjectProperty<>(this, "instrument",
            AdditiveInstrument.SINE);
    private final ObjectProperty<MidiProgram> midiProgram = new SimpleObjectProperty<>(this, "midiProgram",
            MidiProgram.DEFAULT);
    private final DoubleProperty volume = new SimpleDoubleProperty(this, "volume", 0.3);
    private final DoubleProperty balance = new SimpleDoubleProperty(this, "balance", 0);
    private final ObjectProperty<ConcertPitch> concertPitch = new SimpleObjectProperty<>(this, "concertPitch",
            ConcertPitch.STANDARD);
    private final BooleanProperty showKeyLabels = new SimpleBooleanProperty(this, "showKeyLabels", true);

    /// Creates a new instance of the main view model with the stored settings.
    public MainViewModel() {
        // A public constructor without arguments is required, because the FXML loader creates the
        // view model itself
        this(new Synthesizer(), MidiOutput.findAll());
    }

    /// Creates a view model for the given synthesizer and MIDI devices with the stored settings.
    ///
    /// @param synthesizer the synthesizer to control
    /// @param midiOutputs the MIDI devices that can be selected instead, not open
    MainViewModel(final Synthesizer synthesizer, final List<MidiOutput> midiOutputs) {
        this.synthesizer = synthesizer;
        this.midiOutputs = List.copyOf(midiOutputs);

        this.soundSources.add(SoundSource.ADDITIVE);
        this.midiOutputs.forEach(output -> this.soundSources.add(new SoundSource.Midi(output)));

        loadSettings();
        this.midi.set(getSoundSource() instanceof SoundSource.Midi);

        this.soundSource.addListener((_, oldValue, newValue) -> switchSoundSource(oldValue, newValue));
        this.instrument.addListener((_, _, newValue) -> this.synthesizer.setInstrument(newValue));
        this.midiProgram.addListener((_, _, newValue) -> applyToMidiOutputs(output -> output.setProgram(newValue)));
        this.volume.addListener((_, _, newValue) -> applyVolume(newValue.doubleValue()));
        this.balance.addListener((_, _, newValue) -> applyBalance(newValue.doubleValue()));
        this.concertPitch.addListener((_, _, newValue) -> applyToMidiOutputs(
                output -> output.setConcertPitch(newValue.getFrequency())));

        this.synthesizer.setInstrument(getInstrument());
        applyVolume(getVolume());
        applyBalance(getBalance());
        applyToMidiOutputs(output -> {
            output.setProgram(getMidiProgram());
            output.setConcertPitch(getConcertPitch().getFrequency());
        });
    }

    /// Opens the audio output and starts rendering, and opens the MIDI device if one is selected.
    ///
    /// A MIDI device that cannot be opened does not keep the application from starting; it is reported
    /// to the handler set with [#setOnMidiFailure(Consumer)] instead.
    ///
    /// @throws IllegalStateException if the audio output is not available
    public void start() {
        this.synthesizer.start();
        startMidi();
    }

    /// Opens the MIDI device if one is selected, and from now on every device as soon as it is selected.
    ///
    /// Separate from [#start()], so that the tests can play a MIDI device without an audio output.
    void startMidi() {
        this.started = true;

        if (getSoundSource() instanceof SoundSource.Midi(final var output)) {
            openMidiOutput(output);
        }
    }

    /// Stores the settings, stops all sound and releases the audio output and the MIDI device.
    public void close() {
        close(getSoundSource());
    }

    /// Stores the settings with another sound source for the next start, stops all sound and releases the audio
    /// output and the MIDI device.
    ///
    /// The other sound source is not selected, so a MIDI device is not opened just to be closed again.
    ///
    /// @param nextSoundSource the sound source to start with the next time
    public void close(final SoundSource nextSoundSource) {
        storeSettings(nextSoundSource);
        this.midiOutputs.forEach(MidiOutput::close);
        this.synthesizer.close();
        this.started = false;
    }

    /// Sets the handler told about a MIDI device that cannot be opened.
    ///
    /// The selection stays on the device, so the handler decides what happens next. It is called on the
    /// thread that selected the device.
    ///
    /// @param handler receives the name of the device
    public void setOnMidiFailure(final Consumer<String> handler) {
        this.onMidiFailure = handler;
    }

    /// Hands the keys over from one sound source to the other.
    ///
    /// The notes of the keys still held are released on the old source, because no release would ever
    /// reach it otherwise. They are not started on the new one: a key starts its note when it goes down.
    ///
    /// @param oldSource the source that played so far
    /// @param newSource the source that plays from now on
    private void switchSoundSource(final SoundSource oldSource, final SoundSource newSource) {
        this.heldNotes.stream().forEach(note -> noteOff(oldSource, note));

        if (oldSource instanceof SoundSource.Midi(final var output)) {
            output.close();
        }

        this.noteHistory.clear();
        this.midi.set(newSource instanceof SoundSource.Midi);

        if (this.started && newSource instanceof SoundSource.Midi(final var output)) {
            openMidiOutput(output);
        }
    }

    /// Opens a MIDI device and reports it if that fails.
    ///
    /// @param output the device
    private void openMidiOutput(final MidiOutput output) {
        try {
            output.open();
        } catch (final IllegalStateException ex) {
            System.getLogger(MainViewModel.class.getName()).log(Level.WARNING, ex.getMessage(), ex);
            this.onMidiFailure.accept(output.getName());
        }
    }

    /// Passes the volume on to every sound source.
    ///
    /// @param value the volume from 0 to 1
    private void applyVolume(final double value) {
        this.synthesizer.setVolume(value);
        applyToMidiOutputs(output -> output.setVolume(value));
    }

    /// Passes the stereo position on to every sound source.
    ///
    /// @param value the position from -1 to 1
    private void applyBalance(final double value) {
        this.synthesizer.setBalance(value);
        applyToMidiOutputs(output -> output.setBalance(value));
    }

    /// Changes a setting of every MIDI device, whether it is open or not, so that a device selected later
    /// starts with the current settings.
    ///
    /// @param action changes the setting of one device
    private void applyToMidiOutputs(final Consumer<MidiOutput> action) {
        this.midiOutputs.forEach(action);
    }

    /// Reads the settings from the preferences. A value that is missing or makes no sense leaves the
    /// default in place.
    private void loadSettings() {
        setSoundSource(find(getSoundSources(), SoundSource::getKey, SOUND_SOURCE, getSoundSource()));
        setInstrument(find(getInstruments(), Instrument::getKey, INSTRUMENT, getInstrument()));
        setMidiProgram(find(getMidiPrograms(), program -> String.valueOf(program.number()), MIDI_PROGRAM,
                getMidiProgram()));
        setVolume(loadNumber(VOLUME, 0, 1, getVolume()));
        setBalance(loadNumber(BALANCE, -1, 1, getBalance()));
        setConcertPitch(find(getConcertPitches(), ConcertPitch::getKey, CONCERT_PITCH, getConcertPitch()));
        setShowKeyLabels(this.preferences.getBoolean(SHOW_KEY_LABELS, isShowKeyLabels()));
    }

    /// Writes the settings to the preferences.
    ///
    /// @param nextSoundSource the sound source to store
    private void storeSettings(final SoundSource nextSoundSource) {
        this.preferences.put(SOUND_SOURCE, nextSoundSource.getKey());
        this.preferences.put(INSTRUMENT, getInstrument().getKey());
        this.preferences.put(MIDI_PROGRAM, String.valueOf(getMidiProgram().number()));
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
    /// The note is played by the selected sound source. For the additive synthesizer the frequency is
    /// derived from the concert pitch at this moment. A concert pitch that is changed later therefore
    /// applies to the notes played from then on, while the notes still sounding keep the frequency they
    /// started with.
    ///
    /// @param midiNote the MIDI note number
    public void noteOn(final int midiNote) {
        this.heldNotes.set(midiNote);

        switch (getSoundSource()) {
            case SoundSource.Additive _ -> this.synthesizer.noteOn(midiNote,
                    Pitch.toFrequency(midiNote, getConcertPitch().getFrequency()));
            case SoundSource.Midi(var output) -> {
                output.noteOn(midiNote);
                this.noteHistory.noteOn(midiNote);
            }
        }
    }

    /// Releases the note of a key.
    ///
    /// @param midiNote the MIDI note number
    public void noteOff(final int midiNote) {
        this.heldNotes.clear(midiNote);
        this.noteHistory.noteOff(midiNote);
        noteOff(getSoundSource(), midiNote);
    }

    /// {@return the notes played on the MIDI device since it was selected}
    NoteHistory getNoteHistory() {
        return this.noteHistory;
    }

    /// Releases a note on a sound source.
    ///
    /// @param source   the source playing the note
    /// @param midiNote the MIDI note number
    private void noteOff(final SoundSource source, final int midiNote) {
        switch (source) {
            case SoundSource.Additive _ -> this.synthesizer.noteOff(midiNote);
            case SoundSource.Midi(var output) -> output.noteOff(midiNote);
        }
    }

    /// {@return the number of frames to read for one picture of the waveform}
    ///
    /// Enough for the longest time the display covers, and for looking back from there by a full period of the
    /// lowest partial to find the point it starts drawing at.
    public int getSampleFrames() {
        final var longest = (int) Math.round(MAX_WINDOW_TIME * Synthesizer.SAMPLE_RATE);
        return Math.min(longest + getLookBackFrames(MIN_FREQUENCY * MIN_RATIO), WaveformBuffer.getCapacity());
    }

    /// Returns the number of frames the display of the waveform looks back to find the point it starts at.
    ///
    /// This is a full period of the lowest partial, but never less than one of the lowest key. In a chord the
    /// partials meet much more rarely than once per period, so a high one needs more than that.
    ///
    /// @param lowestFrequency the frequency of the lowest partial in Hertz
    /// @return the number of frames
    public int getLookBackFrames(final double lowestFrequency) {
        // One extra frame, so a full period is always enclosed by two samples that can be compared
        return (int) Math.ceil(Synthesizer.SAMPLE_RATE / Math.min(lowestFrequency, MIN_FREQUENCY)) + 1;
    }

    /// Returns the frequency of the lowest partial that currently sounds.
    ///
    /// @return the frequency in Hertz, or 0 if there is silence
    public double readLowestFrequency() {
        final var count = readSpectrum(this.soundingNotes, this.soundingFrequencies, this.soundingLevels);
        var lowest = 0d;
        for (var index = 0; index < count; index++) {
            if (lowest == 0 || this.soundingFrequencies[index] < lowest) {
                lowest = this.soundingFrequencies[index];
            }
        }
        return lowest;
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

    /// {@return the property for the selectable sound sources, the additive synthesizer first}
    public ReadOnlyListProperty<SoundSource> soundSourcesProperty() {
        return this.soundSources.getReadOnlyProperty();
    }

    /// {@return the selectable sound sources, the additive synthesizer first}
    public ObservableList<SoundSource> getSoundSources() {
        return soundSourcesProperty().get();
    }

    /// {@return the property for the selectable General MIDI programs}
    public ReadOnlyListProperty<MidiProgram> midiProgramsProperty() {
        return this.midiPrograms.getReadOnlyProperty();
    }

    /// {@return the selectable General MIDI programs}
    public ObservableList<MidiProgram> getMidiPrograms() {
        return midiProgramsProperty().get();
    }

    /// {@return the property for the sound source}
    public ObjectProperty<SoundSource> soundSourceProperty() {
        return this.soundSource;
    }

    /// {@return what produces the sound of the keys}
    public SoundSource getSoundSource() {
        return soundSourceProperty().get();
    }

    /// Selects what produces the sound of the keys.
    ///
    /// A MIDI device is opened at once if the view model has been started, and the one selected before
    /// is closed.
    ///
    /// @param soundSource the sound source
    public void setSoundSource(final SoundSource soundSource) {
        soundSourceProperty().set(soundSource);
    }

    /// {@return the property telling whether a MIDI device plays the keys}
    public ReadOnlyBooleanProperty midiProperty() {
        return this.midi.getReadOnlyProperty();
    }

    /// {@return whether a MIDI device plays the keys rather than the additive synthesizer}
    public boolean isMidi() {
        return midiProperty().get();
    }

    /// {@return the property for the General MIDI program}
    public ObjectProperty<MidiProgram> midiProgramProperty() {
        return this.midiProgram;
    }

    /// {@return the General MIDI program a MIDI device plays the notes with}
    public MidiProgram getMidiProgram() {
        return midiProgramProperty().get();
    }

    /// Sets the General MIDI program a MIDI device plays the notes with.
    ///
    /// @param midiProgram the program
    public void setMidiProgram(final MidiProgram midiProgram) {
        midiProgramProperty().set(midiProgram);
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
