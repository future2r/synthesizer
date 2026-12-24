package name.ulbricht.synthesizer.audio;

import java.util.ArrayList;
import java.util.List;

import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;

/// Plays the notes of the keyboard on a MIDI device instead of rendering them itself.
///
/// The device may be a synthesizer of the operating system, the one built into Java or an instrument
/// connected to a MIDI output. Either way the device produces the sound and plays it on its own audio
/// output, so nothing of it passes through the application.
///
/// All notes are sent on the first channel. Program, volume, balance and concert pitch are kept here
/// and sent again whenever the device is opened, so they can be set while it is closed.
///
/// An instance is meant to be used from a single thread.
public final class MidiOutput {

    /// The channel all messages are sent on, the first one. Channel 10 would play drums.
    static final int CHANNEL = 0;

    /// The velocity of every note. The keyboard on the screen cannot tell how hard a key is hit.
    static final int VELOCITY = 100;

    /// Largest value of a controller.
    private static final int MAX_VALUE = 127;

    /// Controller value of the centered balance.
    private static final int PAN_CENTER = 64;

    /// Pitch bend value that leaves the pitch unchanged.
    private static final int PITCH_BEND_CENTER = 8192;

    /// Largest pitch bend value.
    private static final int PITCH_BEND_MAX = 16383;

    /// Semitones the pitch bend reaches in either direction. Two is the General MIDI default, and it is
    /// set explicitly when the device is opened.
    private static final int PITCH_BEND_RANGE = 2;

    /// Frequency of A4 the devices are tuned to.
    public static final double DEVICE_PITCH = 440;

    // Controller numbers
    private static final int DATA_ENTRY = 6;
    private static final int CHANNEL_VOLUME = 7;
    private static final int PAN = 10;
    private static final int DATA_ENTRY_FINE = 38;
    private static final int RPN_FINE = 100;
    private static final int RPN_COARSE = 101;
    private static final int ALL_NOTES_OFF = 123;

    /// Registered parameter number of the pitch bend range.
    private static final int RPN_PITCH_BEND_RANGE = 0;

    /// Registered parameter number that selects no parameter, so a stray data entry changes nothing.
    private static final int RPN_NONE = 127;

    private final MidiDevice device;
    private Receiver receiver;

    private MidiProgram program = MidiProgram.DEFAULT;
    private double volume = 0.3;
    private double balance;
    private double concertPitch = DEVICE_PITCH;

    /// Creates an output for the given device without opening it.
    ///
    /// @param device the device, which has to accept messages
    public MidiOutput(final MidiDevice device) {
        this.device = device;
    }

    /// Finds the devices notes can be sent to.
    ///
    /// Sequencers are left out, because they record and play back rather than sound, and so are the
    /// devices that only send, like a keyboard connected to a MIDI input. None of the devices is opened.
    ///
    /// @return an output for every such device, in the order the system lists them
    public static List<MidiOutput> findAll() {
        final var outputs = new ArrayList<MidiOutput>();
        for (final var info : MidiSystem.getMidiDeviceInfo()) {
            try {
                final var device = MidiSystem.getMidiDevice(info);
                if (!(device instanceof Sequencer) && device.getMaxReceivers() != 0) {
                    outputs.add(new MidiOutput(device));
                }
            } catch (MidiUnavailableException _) {
                // A device that went away between listing and asking is not offered
            }
        }
        return List.copyOf(outputs);
    }

    /// {@return the name of the device as the system reports it}
    public String getName() {
        return this.device.getDeviceInfo().getName();
    }

    /// {@return whether the device is open and receives the notes}
    public boolean isOpen() {
        return this.receiver != null;
    }

    /// Opens the device and sends it the current settings.
    ///
    /// @throws IllegalStateException if the device cannot be opened, because another program uses it
    ///                               or its audio output is not available, for instance
    public void open() {
        if (isOpen()) {
            return;
        }

        try {
            this.device.open();
            this.receiver = this.device.getReceiver();
        } catch (final MidiUnavailableException | IllegalStateException ex) {
            this.device.close();
            throw new IllegalStateException("MIDI device " + getName() + " is not available", ex);
        }

        // The concert pitch relies on the range, which a device may have been left at another value of
        setPitchBendRange();
        sendProgram();
        sendVolume();
        sendBalance();
        sendConcertPitch();
    }

    /// Silences all notes and releases the device.
    public void close() {
        if (!isOpen()) {
            return;
        }

        send(ShortMessage.CONTROL_CHANGE, ALL_NOTES_OFF, 0);
        this.receiver.close();
        this.receiver = null;
        this.device.close();
    }

    /// Starts a note.
    ///
    /// @param midiNote the MIDI note number
    public void noteOn(final int midiNote) {
        send(ShortMessage.NOTE_ON, midiNote, VELOCITY);
    }

    /// Releases a note.
    ///
    /// @param midiNote the MIDI note number
    public void noteOff(final int midiNote) {
        send(ShortMessage.NOTE_OFF, midiNote, 0);
    }

    /// Selects the sound the notes are played with. Notes that already sound keep theirs.
    ///
    /// @param program the program
    public void setProgram(final MidiProgram program) {
        this.program = program;
        sendProgram();
    }

    /// Sets the volume.
    ///
    /// @param volume the volume from 0 for silence to 1 for full scale
    public void setVolume(final double volume) {
        this.volume = volume;
        sendVolume();
    }

    /// Sets the stereo position.
    ///
    /// @param balance the position from -1 for fully left over 0 for centered to 1 for fully right
    public void setBalance(final double balance) {
        this.balance = balance;
        sendBalance();
    }

    /// Tunes the device to a concert pitch.
    ///
    /// A MIDI device is tuned to 440 Hz and offers no standard way to change that, so the pitch is bent
    /// instead. Unlike the synthesizer of this application, the bend applies to the notes that already
    /// sound as well.
    ///
    /// @param frequency the frequency of A4 in Hertz
    public void setConcertPitch(final double frequency) {
        this.concertPitch = frequency;
        sendConcertPitch();
    }

    /// Converts a volume into the value of the channel volume controller.
    ///
    /// General MIDI turns the controller value into a gain of its square, so the square root makes the
    /// volume a linear amplitude like the one the synthesizer of this application uses.
    ///
    /// @param volume the volume from 0 to 1
    /// @return the controller value from 0 to 127
    public static int toVolume(final double volume) {
        return (int) Math.round(Math.sqrt(Math.clamp(volume, 0, 1)) * MAX_VALUE);
    }

    /// Converts a balance into the value of the pan controller.
    ///
    /// @param balance the position from -1 to 1
    /// @return the controller value from 0 for fully left over 64 for centered to 127 for fully right
    public static int toPan(final double balance) {
        final var clamped = Math.clamp(balance, -1, 1);
        // The center is not in the middle of 0 to 127, so the two sides have different lengths
        final var side = clamped < 0 ? PAN_CENTER : MAX_VALUE - PAN_CENTER;
        return (int) Math.round(PAN_CENTER + clamped * side);
    }

    /// Converts a concert pitch into a pitch bend value.
    ///
    /// @param frequency the frequency of A4 in Hertz
    /// @return the pitch bend value from 0 to 16383, 8192 for 440 Hz
    static int toPitchBend(final double frequency) {
        final var semitones = 12 * Math.log(frequency / DEVICE_PITCH) / Math.log(2);
        final var value = PITCH_BEND_CENTER + Math.round(semitones / PITCH_BEND_RANGE * PITCH_BEND_CENTER);
        return Math.clamp(value, 0, PITCH_BEND_MAX);
    }

    /// Sets the range of the pitch bend through its registered parameter.
    private void setPitchBendRange() {
        send(ShortMessage.CONTROL_CHANGE, RPN_COARSE, 0);
        send(ShortMessage.CONTROL_CHANGE, RPN_FINE, RPN_PITCH_BEND_RANGE);
        send(ShortMessage.CONTROL_CHANGE, DATA_ENTRY, PITCH_BEND_RANGE);
        send(ShortMessage.CONTROL_CHANGE, DATA_ENTRY_FINE, 0);
        send(ShortMessage.CONTROL_CHANGE, RPN_COARSE, RPN_NONE);
        send(ShortMessage.CONTROL_CHANGE, RPN_FINE, RPN_NONE);
    }

    private void sendProgram() {
        send(ShortMessage.PROGRAM_CHANGE, this.program.number(), 0);
    }

    private void sendVolume() {
        send(ShortMessage.CONTROL_CHANGE, CHANNEL_VOLUME, toVolume(this.volume));
    }

    private void sendBalance() {
        send(ShortMessage.CONTROL_CHANGE, PAN, toPan(this.balance));
    }

    private void sendConcertPitch() {
        final var value = toPitchBend(this.concertPitch);
        // The 14 bit value is sent in two parts of 7 bits, the lower part first
        send(ShortMessage.PITCH_BEND, value & MAX_VALUE, value >> 7);
    }

    /// Sends a message on the channel if the device is open.
    ///
    /// @param command the command
    /// @param data1   the first data byte
    /// @param data2   the second data byte
    private void send(final int command, final int data1, final int data2) {
        if (!isOpen()) {
            return;
        }

        try {
            this.receiver.send(new ShortMessage(command, CHANNEL, data1, data2), -1);
        } catch (final InvalidMidiDataException ex) {
            // The values are computed here and always in range
            throw new IllegalArgumentException(ex);
        } catch (IllegalStateException _) {
            // A device that went away, because it was unplugged for instance, simply stays silent
        }
    }
}
