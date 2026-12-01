package name.ulbricht.synthesizer.audio;

/// The course the amplitude of a whole note takes on top of its partials.
///
/// There is no decay and no sustain level here, although a synthesizer envelope usually has both. The
/// fading of a note sits in the decay time of its [Partial]s instead, and it belongs there: a piano
/// does not fade as a whole, its upper partials fall away much faster than its fundamental. A note
/// that fades and one that holds differ in their partials, not in this envelope, which is why a
/// sustain level would have nothing left to say.
///
/// @param attackTime  the time in seconds the amplitude needs to rise to full scale
/// @param releaseTime the time in seconds the amplitude needs to fall back to silence after the key
///                    has been released
public record Envelope(double attackTime, double releaseTime) {

    /// Checks the values of an envelope.
    public Envelope {
        if (!(attackTime > 0)) {
            throw new IllegalArgumentException("The attack time has to be positive: " + attackTime);
        }
        if (!(releaseTime > 0)) {
            throw new IllegalArgumentException("The release time has to be positive: " + releaseTime);
        }
    }
}
