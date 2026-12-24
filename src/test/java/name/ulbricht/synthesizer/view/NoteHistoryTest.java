package name.ulbricht.synthesizer.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import name.ulbricht.synthesizer.view.NoteHistory.Entry;

/// Tests what is remembered of the notes played on a MIDI device.
class NoteHistoryTest {

    private final AtomicLong time = new AtomicLong(100);
    private final NoteHistory history = new NoteHistory();

    NoteHistoryTest() {
        this.history.setClock(this.time::get);
    }

    @Test
    void notesKeepTheTimesOfTheirKeys() {
        this.history.noteOn(64);
        this.time.set(200);
        this.history.noteOn(60);
        assertEquals(List.of(60, 64), this.history.getHeldNotes());

        this.time.set(300);
        this.history.noteOff(64);
        this.history.noteOff(70);
        assertEquals(List.of(60), this.history.getHeldNotes());
        assertEquals(List.of(new Entry(64, 100, 300), new Entry(60, 200, Long.MAX_VALUE)), this.history.getEntries());
    }

    @Test
    void repeatedNoteIsRememberedTwice() {
        this.history.noteOn(60);
        this.history.noteOff(60);
        this.time.set(200);
        this.history.noteOn(60);
        assertEquals(List.of(new Entry(60, 100, 100), new Entry(60, 200, Long.MAX_VALUE)), this.history.getEntries());
    }

    @Test
    void onlyReleasedNotesAreForgotten() {
        this.history.noteOn(60);
        this.history.noteOn(64);
        this.history.noteOff(64);
        this.time.addAndGet(NoteHistory.WINDOW + 1);
        this.history.noteOn(67);
        assertEquals(List.of(60, 67), this.history.getEntries().stream().map(Entry::note).toList());

        this.history.clear();
        assertEquals(List.of(), this.history.getEntries());
    }
}
