package name.ulbricht.synthesizer.audio;

/// The instruments that consist of a single plain waveform.
///
/// Adding another waveform means adding one constant. Note that everything but the sine carries
/// overtones far above the fundamental, which alias audibly in the upper octaves and therefore need
/// to be band limited before they are worth offering.
public enum Waveform implements Instrument {

    /// A pure sine, the sound of one frequency without any overtone.
    SINE("instrument.sine") {
        @Override
        public double sample(final double phase) {
            return Math.sin(phase);
        }
    };

    private final String key;

    /// Creates a waveform.
    ///
    /// @param key the key of the display name in the resource bundle
    Waveform(final String key) {
        this.key = key;
    }

    @Override
    public String getKey() {
        return this.key;
    }

    /// Returns the value of the wave at the given point of its period.
    ///
    /// Declared abstract again although [Instrument] already declares it, because only then may the
    /// constants provide their implementation in a class body of their own.
    ///
    /// @param phase the phase of the fundamental from 0 to 2π
    /// @return the sample value from -1 to 1
    @Override
    public abstract double sample(double phase);
}
