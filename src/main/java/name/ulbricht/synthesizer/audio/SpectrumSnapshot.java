package name.ulbricht.synthesizer.audio;

/// Holds the frequency and the level of every partial that currently sounds, so they can be displayed.
///
/// Unlike [WaveformBuffer] this is not a stream of samples but a picture of a state, and that changes
/// what it takes to hand it over safely. The writer overwrites the same places every block, so a single
/// buffer would tear: the display would read the frequency of one partial together with the level of
/// another and draw a line where nothing sounds.
///
/// Three buffers in turn solve that without a lock. The writer fills one, publishes it with a single
/// volatile write and moves on to the next, so the buffer it just published is not touched again for two
/// more blocks, which is about 10 ms. The display copies it out within microseconds of a pulse.
///
/// Reading the fields of the voices directly from the user interface thread would be a data race
/// instead: access to a `double` is not guaranteed to be atomic without `volatile`, so a level could be
/// read half written.
public final class SpectrumSnapshot {

    /// Number of partials the snapshot can hold, which is every voice with all of its partials.
    private static final int CAPACITY = Synthesizer.MAX_VOICES * Voice.MAX_PARTIALS;

    /// Number of buffers used in turn.
    private static final int BUFFERS = 3;

    private final int[][] notes = new int[BUFFERS][CAPACITY];
    private final double[][] frequencies = new double[BUFFERS][CAPACITY];
    private final double[][] levels = new double[BUFFERS][CAPACITY];
    private final int[] counts = new int[BUFFERS];

    /// Buffer the writer is filling. Touched by the writer only.
    private int writing;

    /// Partials written into the buffer being filled. Touched by the writer only.
    private int writingCount;

    /// Buffer the reader may use, or -1 while nothing has been published yet.
    private volatile int readable = -1;

    /// Creates a snapshot to which nothing has been published yet.
    public SpectrumSnapshot() {
    }

    /// {@return the number of partials the snapshot can hold}
    public static int getCapacity() {
        return CAPACITY;
    }

    /// Starts a new set of partials.
    ///
    /// Called by the audio thread once per block.
    public void begin() {
        this.writingCount = 0;
    }

    /// Adds one partial to the set being built.
    ///
    /// Called by the audio thread. A partial beyond the capacity is dropped, which cannot happen as
    /// long as the capacity is derived from the number of voices and their partials.
    ///
    /// @param note      the MIDI note number of the note the partial belongs to
    /// @param frequency the frequency of the partial in Hertz
    /// @param level     the amplitude of the partial from 0 to 1
    public void add(final int note, final double frequency, final double level) {
        if (this.writingCount >= CAPACITY) {
            return;
        }

        this.notes[this.writing][this.writingCount] = note;
        this.frequencies[this.writing][this.writingCount] = frequency;
        this.levels[this.writing][this.writingCount] = level;
        this.writingCount++;
    }

    /// Makes the set built since [#begin()] visible to the reader and moves on to the next buffer.
    ///
    /// Called by the audio thread once per block. The volatile write is the only barrier involved, and
    /// it publishes both the values and their count at once.
    public void publish() {
        this.counts[this.writing] = this.writingCount;
        this.readable = this.writing;
        this.writing = (this.writing + 1) % BUFFERS;
    }

    /// Copies the most recently published set into the given arrays.
    ///
    /// @param notesOut       receives the MIDI note numbers
    /// @param frequenciesOut receives the frequencies in Hertz
    /// @param levelsOut      receives the amplitudes from 0 to 1
    /// @return the number of partials copied, 0 while nothing has been published yet
    public int read(final int[] notesOut, final double[] frequenciesOut, final double[] levelsOut) {
        final var buffer = this.readable;
        if (buffer < 0) {
            return 0;
        }

        final var count = Math.min(Math.min(notesOut.length, frequenciesOut.length),
                Math.min(levelsOut.length, this.counts[buffer]));

        System.arraycopy(this.notes[buffer], 0, notesOut, 0, count);
        System.arraycopy(this.frequencies[buffer], 0, frequenciesOut, 0, count);
        System.arraycopy(this.levels[buffer], 0, levelsOut, 0, count);

        return count;
    }
}
