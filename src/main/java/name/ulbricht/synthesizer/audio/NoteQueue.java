package name.ulbricht.synthesizer.audio;

/// Hands note events from the user interface over to the audio thread.
///
/// The queue carries no lock, because blocking the audio thread would be audible. It is a ring buffer
/// with a single writer and a single reader, so the only synchronization it needs are the two
/// counters: the writer fills a slot and then publishes it with one volatile write, the reader takes
/// a slot and then reports it consumed with one volatile write.
///
/// A queue is used rather than an array holding the state of every key, because a key that is pressed
/// and released between two blocks would leave no trace in such an array. The queue keeps every event.
public final class NoteQueue {

    /// Number of events the queue holds. A power of two, so the index wraps with a mask.
    private static final int CAPACITY = 256;

    /// Mask that wraps an index into the queue.
    private static final int MASK = CAPACITY - 1;

    private final int[] notes = new int[CAPACITY];
    private final double[] frequencies = new double[CAPACITY];
    private final boolean[] noteOns = new boolean[CAPACITY];

    /// Events written so far. Changed by the writer only.
    private volatile long written;

    /// Events read so far. Changed by the reader only.
    private volatile long read;

    // The event read last. Touched by the reader only and therefore not volatile.
    private int note;
    private double frequency;
    private boolean noteOn;

    /// Creates an empty queue.
    public NoteQueue() {
    }

    /// Appends an event.
    ///
    /// Called by the user interface thread.
    ///
    /// @param note      the MIDI note number
    /// @param frequency the frequency in Hertz, ignored when the note is released
    /// @param noteOn    `true` when the note starts, `false` when it is released
    public void write(final int note, final double frequency, final boolean noteOn) {
        // A full queue means the audio thread no longer reads. Dropping the event is the only option
        // left, because waiting for room would block the user interface.
        if (this.written - this.read >= CAPACITY) {
            return;
        }

        final var slot = (int) this.written & MASK;
        this.notes[slot] = note;
        this.frequencies[slot] = frequency;
        this.noteOns[slot] = noteOn;

        // The volatile write publishes the slot filled above
        this.written = this.written + 1;
    }

    /// Reads the next event into the properties of this queue.
    ///
    /// Called by the audio thread once per block until it returns `false`.
    ///
    /// @return `true` if an event was read, `false` if the queue is empty
    public boolean read() {
        if (this.read >= this.written) {
            return false;
        }

        final var slot = (int) this.read & MASK;
        this.note = this.notes[slot];
        this.frequency = this.frequencies[slot];
        this.noteOn = this.noteOns[slot];

        // The volatile write reports the slot free for the writer
        this.read = this.read + 1;
        return true;
    }

    /// {@return the MIDI note number of the event read last}
    public int getNote() {
        return this.note;
    }

    /// {@return the frequency in Hertz of the event read last}
    public double getFrequency() {
        return this.frequency;
    }

    /// {@return whether the event read last starts a note}
    public boolean isNoteOn() {
        return this.noteOn;
    }
}
