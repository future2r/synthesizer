package name.ulbricht.synthesizer.audio;

import java.util.List;

/// Describes the sound of an instrument as a set of sines and the course of its amplitude.
///
/// Every periodic sound is a sum of sines, so this is not a simplification but the general case: a
/// list of partials with their frequency ratios, amplitudes and decay times covers an organ as well as
/// a bell. Adding an instrument means adding numbers, not code.
///
/// The interface deliberately says nothing about how a note is rendered. That leaves room for an
/// instrument that follows a different method altogether, a plucked string modelled as a delay line
/// for instance, which could never be described as a sum of sines.
public interface Instrument {

    /// {@return the key of the display name in the resource bundle}
    String getKey();

    /// {@return the sines this instrument is built from}
    ///
    /// The list is never modified and may be shared between all notes of this instrument.
    List<Partial> getPartials();

    /// {@return the course the amplitude of a note takes}
    Envelope getEnvelope();

    /// {@return all instruments that can be selected}
    static List<Instrument> getAll() {
        return List.<Instrument>of(AdditiveInstrument.values());
    }
}
