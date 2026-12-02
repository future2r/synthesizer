package name.ulbricht.synthesizer.audio;

/// Renders a synthesizer without an audio output, for tests in other packages.
public final class SynthesizerRendering {

    private SynthesizerRendering() {
    }

    /// Renders blocks of the given synthesizer for the given time, filling its waveform buffer and
    /// its spectrum snapshot.
    ///
    /// @param synthesizer the synthesizer, not started
    /// @param seconds     the time to render
    public static void render(final Synthesizer synthesizer, final double seconds) {
        final var block = new byte[Synthesizer.BLOCK_FRAMES * Synthesizer.BYTES_PER_FRAME];
        final var blocks = (int) Math.ceil(seconds * Synthesizer.SAMPLE_RATE / Synthesizer.BLOCK_FRAMES);
        for (var i = 0; i < blocks; i++) {
            synthesizer.renderBlock(block);
        }
    }
}
