package name.ulbricht.synthesizer.audio;

/// The pitch the instrument is tuned to, given as the frequency of A4.
///
/// The value is not a matter of taste but of tradition: baroque ensembles play noticeably lower than
/// modern orchestras, and orchestras have been tuning a little higher over the last century.
public enum ConcertPitch {

    /// Tuning of baroque ensembles.
    BAROQUE(415, "concertPitch.baroque"),

    /// Tuning of the classical era.
    CLASSICAL(430, "concertPitch.classical"),

    /// Tuning proposed by Giuseppe Verdi.
    VERDI(432, "concertPitch.verdi"),

    /// Tuning agreed on in Paris in 1859.
    OLD_STANDARD(435, "concertPitch.oldStandard"),

    /// Tuning standardized as ISO 16, the usual default.
    STANDARD(440, "concertPitch.standard"),

    /// Tuning many orchestras use today.
    ORCHESTRA(442, "concertPitch.orchestra"),

    /// Tuning of orchestras that play at the upper end of the usual range.
    HIGH(443, "concertPitch.high");

    private final double frequency;
    private final String key;

    /// Creates a concert pitch.
    ///
    /// @param frequency the frequency of A4 in Hertz
    /// @param key       the key of the display name in the resource bundle
    ConcertPitch(final double frequency, final String key) {
        this.frequency = frequency;
        this.key = key;
    }

    /// {@return the frequency of A4 in Hertz}
    public double getFrequency() {
        return this.frequency;
    }

    /// {@return the key of the display name in the resource bundle}
    public String getKey() {
        return this.key;
    }
}
