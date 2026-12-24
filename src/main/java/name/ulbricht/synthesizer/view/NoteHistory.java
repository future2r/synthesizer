package name.ulbricht.synthesizer.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/// Remembers which notes were played in the last seconds, and which of them are still held.
///
/// This is all the application knows about the notes a MIDI device plays: when a key went down and when it was
/// released. How long the note sounds after that is up to the device.
final class NoteHistory {

    /// Time in nanoseconds a note is remembered after its release.
    static final long WINDOW = 5_000_000_000L;

    /// A note of the history.
    ///
    /// @param note  the MIDI note number
    /// @param start the time the key went down, in nanoseconds
    /// @param end   the time the key was released, or [Long#MAX_VALUE] while it is held
    record Entry(int note, long start, long end) {

        /// {@return whether the key is still held}
        boolean isHeld() {
            return this.end == Long.MAX_VALUE;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private LongSupplier clock = System::nanoTime;

    /// Replaces the clock.
    ///
    /// @param clock returns the time in nanoseconds
    void setClock(final LongSupplier clock) {
        this.clock = clock;
    }

    /// {@return the current time in nanoseconds, to be compared with the times of the entries}
    long getTime() {
        return this.clock.getAsLong();
    }

    /// Adds a note whose key has gone down.
    ///
    /// @param note the MIDI note number
    void noteOn(final int note) {
        final var now = getTime();
        this.entries.removeIf(entry -> !entry.isHeld() && now - entry.end() > WINDOW);
        this.entries.add(new Entry(note, now, Long.MAX_VALUE));
    }

    /// Ends a note whose key has been released. Does nothing if the note is not held.
    ///
    /// @param note the MIDI note number
    void noteOff(final int note) {
        final var now = getTime();
        this.entries.replaceAll(entry -> entry.isHeld() && entry.note() == note
                ? new Entry(note, entry.start(), now)
                : entry);
    }

    /// Forgets all notes.
    void clear() {
        this.entries.clear();
    }

    /// {@return the notes in the order their keys went down, including some that are older than the window}
    List<Entry> getEntries() {
        return List.copyOf(this.entries);
    }

    /// {@return the MIDI note numbers of the notes that are held, the lowest first}
    List<Integer> getHeldNotes() {
        return this.entries.stream().filter(Entry::isHeld).map(Entry::note).distinct().sorted().toList();
    }
}
