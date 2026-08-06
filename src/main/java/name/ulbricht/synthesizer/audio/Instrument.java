package name.ulbricht.synthesizer.audio;

import java.util.List;

/// Defines the shape of the wave one voice of the synthesizer produces.
///
/// The single sample method takes the phase of the fundamental rather than a finished curve. That is
/// what keeps the interface open for instruments built from several superimposed waves: their
/// partials are integer multiples of the fundamental, so they can be derived from the same phase
/// without any change to this interface.
///
/// ```java
/// public record AdditiveInstrument(String getKey, double[] amplitudes) implements Instrument {
///     @Override public double sample(final double phase) {
///         var value = 0d;
///         for (var partial = 0; partial < this.amplitudes.length; partial++)
///             value += this.amplitudes[partial] * Math.sin((partial + 1) * phase);
///         return value;
///     }
/// }
/// ```
public interface Instrument {

    /// {@return the key of the display name in the resource bundle}
    String getKey();

    /// Returns the value of the wave at the given point of its period.
    ///
    /// @param phase the phase of the fundamental from 0 to 2π
    /// @return the sample value from -1 to 1
    double sample(double phase);

    /// {@return all instruments that can be selected}
    ///
    /// Instruments that are not plain waveforms are added here once they exist.
    static List<Instrument> getAll() {
        return List.<Instrument>of(Waveform.values());
    }
}
