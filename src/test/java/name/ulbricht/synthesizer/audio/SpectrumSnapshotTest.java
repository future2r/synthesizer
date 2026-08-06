package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/// Tests the snapshot handing the sounding partials to the display.
class SpectrumSnapshotTest {

    private final int[] notes = new int[SpectrumSnapshot.getCapacity()];
    private final double[] frequencies = new double[SpectrumSnapshot.getCapacity()];
    private final double[] levels = new double[SpectrumSnapshot.getCapacity()];

    @Test
    void nothingIsVisibleBeforeTheFirstPublish() {
        final var snapshot = new SpectrumSnapshot();
        snapshot.begin();
        snapshot.add(69, 440, 1);

        assertEquals(0, read(snapshot));
    }

    @Test
    void publishedSetIsReadBack() {
        final var snapshot = new SpectrumSnapshot();
        snapshot.begin();
        snapshot.add(69, 440, 1);
        snapshot.add(69, 880, 0.5);
        snapshot.publish();

        assertEquals(2, read(snapshot));

        assertEquals(69, this.notes[0]);
        assertEquals(440, this.frequencies[0]);
        assertEquals(1, this.levels[0]);

        assertEquals(880, this.frequencies[1]);
        assertEquals(0.5, this.levels[1]);
    }

    @Test
    void readerNeverSeesASetThatIsStillBeingWritten() {
        final var snapshot = new SpectrumSnapshot();

        snapshot.begin();
        snapshot.add(60, 262, 1);
        snapshot.publish();

        // A second set is being built but not published yet
        snapshot.begin();
        snapshot.add(72, 523, 1);
        snapshot.add(72, 1046, 1);

        // The reader still gets the first set, complete and untouched
        assertEquals(1, read(snapshot));
        assertEquals(60, this.notes[0]);
        assertEquals(262, this.frequencies[0]);
    }

    @Test
    void publishedSetSurvivesWhileTheNextOneIsWritten() {
        final var snapshot = new SpectrumSnapshot();

        snapshot.begin();
        snapshot.add(60, 262, 1);
        snapshot.publish();

        snapshot.begin();
        snapshot.add(64, 330, 1);
        snapshot.publish();

        // The third set goes into yet another buffer, so the second one has to stay readable. That is
        // what the buffers taking turns are for: a single one would already have been overwritten here.
        snapshot.begin();
        snapshot.add(67, 392, 1);

        assertEquals(1, read(snapshot));
        assertEquals(64, this.notes[0]);
        assertEquals(330, this.frequencies[0]);
    }

    @Test
    void partialsBeyondTheCapacityAreDropped() {
        final var snapshot = new SpectrumSnapshot();
        snapshot.begin();

        for (var index = 0; index < SpectrumSnapshot.getCapacity() + 10; index++) {
            snapshot.add(60, 100 + index, 1);
        }
        snapshot.publish();

        assertEquals(SpectrumSnapshot.getCapacity(), read(snapshot));
    }

    /// Reads the published set into the arrays of this test.
    ///
    /// @param snapshot the snapshot to read
    /// @return the number of partials read
    private int read(final SpectrumSnapshot snapshot) {
        return snapshot.read(this.notes, this.frequencies, this.levels);
    }
}
