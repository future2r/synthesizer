package name.ulbricht.synthesizer.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/// Tests the buffer handing the rendered samples to the display.
class WaveformBufferTest {

    @Test
    void nothingIsVisibleBeforeTheFirstPublish() {
        final var buffer = new WaveformBuffer();
        buffer.write(1, -1);

        assertEquals(0, buffer.read(new float[4], new float[4]));
    }

    @Test
    void publishedFramesAreReadOldestFirst() {
        final var buffer = new WaveformBuffer();
        for (var index = 0; index < 4; index++) {
            buffer.write(index, -index);
        }
        buffer.publish();

        final var left = new float[4];
        final var right = new float[4];

        assertEquals(4, buffer.read(left, right));
        assertArrayEquals(new float[] { 0, 1, 2, 3 }, left);
        assertArrayEquals(new float[] { 0, -1, -2, -3 }, right);
    }

    @Test
    void framesWrittenAfterThePublishStayInvisible() {
        final var buffer = new WaveformBuffer();
        buffer.write(1, 1);
        buffer.publish();

        // Not published, so it does not exist as far as the display is concerned
        buffer.write(2, 2);

        final var left = new float[4];
        final var right = new float[4];

        assertEquals(1, buffer.read(left, right));
        assertEquals(1, left[0]);
    }

    @Test
    void onlyTheNewestFramesRemainAfterWrapping() {
        final var buffer = new WaveformBuffer();

        final var total = WaveformBuffer.getCapacity() + 100;
        for (var index = 0; index < total; index++) {
            buffer.write(index, index);
        }
        buffer.publish();

        final var left = new float[8];
        final var right = new float[8];

        assertEquals(8, buffer.read(left, right));
        for (var index = 0; index < left.length; index++) {
            assertEquals(total - left.length + index, left[index], "position " + index);
        }
    }
}
