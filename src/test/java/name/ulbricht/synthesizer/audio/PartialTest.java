package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

/// Tests how the partials and the envelope of an instrument are built and which values they accept.
class PartialTest {

    @Test
    void impossibleValuesAreRejected() {
        for (final var ratio : new double[] {0, -1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> new Partial(ratio, 1, 1));
        }
        for (final var value : new double[] {-1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> new Partial(1, value, 1));
            assertThrows(IllegalArgumentException.class, () -> new Partial(1, 1, value));
        }
        for (final var time : new double[] {0, -1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> new Envelope(time, 1));
            assertThrows(IllegalArgumentException.class, () -> new Envelope(1, time));
        }
    }

    @Test
    void valuesNeedTheSameLength() {
        final var one = new double[] {1};
        final var two = new double[] {1, 2};

        assertThrows(IllegalArgumentException.class, () -> Partial.values(one, two, one));
        assertThrows(IllegalArgumentException.class, () -> Partial.values(one, one, two));
        assertEquals(List.of(new Partial(1, 1), new Partial(2, 2)), Partial.values(two, two));
    }

    @Test
    void seriesCountsFromOne() {
        assertEquals(List.of(new Partial(1, 2, 3), new Partial(2, 4, 6)),
                Partial.series(2, number -> number, number -> 2 * number, number -> 3 * number));
    }

    @Test
    void normalizedPartialsReachFullScale() {
        // Two sines in step never peak together, so each one keeps more than half of full scale
        final var scaled = Partial.normalized(List.of(new Partial(1, 3), new Partial(2, 3, 1)));

        // The largest value of sin(x) + sin(2x) is 1.7602
        assertEquals(1 / 1.7602, scaled.getFirst().amplitude(), 1e-4);
        assertEquals(scaled.getFirst().amplitude(), scaled.getLast().amplitude());
        assertEquals(1, scaled.getLast().decayTime());
    }

    @Test
    void silentPartialsStayAsTheyAre() {
        final var silent = List.of(new Partial(1, 0));

        assertEquals(silent, Partial.normalized(silent));
    }
}
