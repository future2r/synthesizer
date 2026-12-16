package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/// Tests the queue handing the note events over to the audio thread.
class NoteQueueTest {

    @Test
    void emptyQueueReadsNothing() {
        assertFalse(new NoteQueue().read());
    }

    @Test
    void eventsAreReadInTheOrderTheyWereWritten() {
        final var queue = new NoteQueue();

        queue.write(60, 261.6, true);
        queue.write(64, 329.6, true);
        queue.write(60, 0, false);

        assertTrue(queue.read());
        assertEquals(60, queue.getNote());
        assertEquals(261.6, queue.getFrequency());
        assertTrue(queue.isNoteOn());

        assertTrue(queue.read());
        assertEquals(64, queue.getNote());
        assertEquals(329.6, queue.getFrequency());
        assertTrue(queue.isNoteOn());

        assertTrue(queue.read());
        assertEquals(60, queue.getNote());
        assertFalse(queue.isNoteOn());

        assertFalse(queue.read());
    }

    @Test
    void queueWrapsAroundWithoutLosingEvents() {
        final var queue = new NoteQueue();

        // Far more events than the queue holds at once, but never more than one at a time, so the
        // index has to wrap several times
        for (var round = 0; round < 1000; round++) {
            queue.write(21 + round % 88, round, true);

            assertTrue(queue.read(), "round " + round);
            assertEquals(21 + round % 88, queue.getNote());
            assertEquals(round, queue.getFrequency());
        }

        assertFalse(queue.read());
    }

    @Test
    void fullQueueDropsTheNewestEvents() {
        final var queue = new NoteQueue();

        // Nobody reads, and writing must neither block nor overwrite what is already there
        for (var index = 0; index < 1000; index++) {
            queue.write(60, index, true);
        }

        var count = 0;
        while (queue.read()) {
            assertEquals(count, queue.getFrequency());
            count++;
        }
        assertEquals(256, count);

        // Once there is room again, it takes events as before
        queue.write(61, 1, true);
        assertTrue(queue.read());
        assertEquals(61, queue.getNote());
    }
}
