package name.ulbricht.synthesizer.audio;

import java.util.ArrayList;
import java.util.List;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Transmitter;

/// A MIDI device that sounds nothing and records the messages it receives instead.
public final class RecordingMidiDevice implements MidiDevice {

    /// A message as the device received it.
    ///
    /// @param command the command, such as [ShortMessage#NOTE_ON]
    /// @param channel the channel
    /// @param data1   the first data byte
    /// @param data2   the second data byte
    public record Message(int command, int channel, int data1, int data2) {
    }

    private final Info info;
    private final boolean available;
    private final List<Message> messages = new ArrayList<>();
    private boolean open;

    /// Creates a device that can be opened.
    ///
    /// @param name the name of the device
    public RecordingMidiDevice(final String name) {
        this(name, true);
    }

    /// Creates a device.
    ///
    /// @param name      the name of the device
    /// @param available `false` for a device that fails to open, as one in use by another program does
    public RecordingMidiDevice(final String name, final boolean available) {
        this.info = new Info(name, "Test", "Records the messages", "1") {
            // The constructor of Info is protected
        };
        this.available = available;
    }

    /// {@return the messages received so far, the oldest first}
    public List<Message> getMessages() {
        return List.copyOf(this.messages);
    }

    /// Forgets the messages received so far.
    public void clearMessages() {
        this.messages.clear();
    }

    @Override
    public Info getDeviceInfo() {
        return this.info;
    }

    @Override
    public void open() throws MidiUnavailableException {
        if (!this.available) {
            throw new MidiUnavailableException("In use");
        }
        this.open = true;
    }

    @Override
    public void close() {
        this.open = false;
    }

    @Override
    public boolean isOpen() {
        return this.open;
    }

    @Override
    public long getMicrosecondPosition() {
        return -1;
    }

    @Override
    public int getMaxReceivers() {
        return -1;
    }

    @Override
    public int getMaxTransmitters() {
        return 0;
    }

    @Override
    public Receiver getReceiver() {
        if (!this.open) {
            throw new IllegalStateException("Not open");
        }
        return new Receiver() {

            @Override
            public void send(final MidiMessage message, final long timeStamp) {
                if (!RecordingMidiDevice.this.open) {
                    throw new IllegalStateException("Not open");
                }
                final var shortMessage = (ShortMessage) message;
                RecordingMidiDevice.this.messages.add(new Message(shortMessage.getCommand(),
                        shortMessage.getChannel(), shortMessage.getData1(), shortMessage.getData2()));
            }

            @Override
            public void close() {
                // The device stays open
            }
        };
    }

    @Override
    public List<Receiver> getReceivers() {
        return List.of();
    }

    @Override
    public Transmitter getTransmitter() throws MidiUnavailableException {
        throw new MidiUnavailableException("Only receives");
    }

    @Override
    public List<Transmitter> getTransmitters() {
        return List.of();
    }
}
