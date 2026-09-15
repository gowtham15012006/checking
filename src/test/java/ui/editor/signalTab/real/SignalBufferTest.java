package ui.editor.signalTab.real;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class SignalBufferTest {

    @Test
    void testAppendAndToArray() {
        SignalBuffer buffer = new SignalBuffer(8);
        assertEquals(0, buffer.size());

        buffer.append(1.0);
        buffer.append(2.5);
        buffer.append(-3.0);

        assertEquals(3, buffer.size());
        assertEquals(1.0, buffer.get(0));
        assertEquals(2.5, buffer.get(1));
        assertEquals(-3.0, buffer.get(2));

        double[] arr = buffer.toArray();
        assertArrayEquals(new double[]{1.0, 2.5, -3.0}, arr);
    }

    @Test
    void testRollingRecentSamples() {
        SignalBuffer buffer = new SignalBuffer(8);
        for (int i = 0; i < 100; i++) {
            buffer.append(i);
        }

        assertEquals(100, buffer.size());

        double[] recent10 = buffer.getRecentSamples(10);
        assertEquals(10, recent10.length);
        assertEquals(90.0, recent10[0]);
        assertEquals(99.0, recent10[9]);
        assertEquals(90, buffer.getRecentStartOffset(10));

        double[] recentMoreThanSize = buffer.getRecentSamples(150);
        assertEquals(100, recentMoreThanSize.length);
        assertEquals(0.0, recentMoreThanSize[0]);
        assertEquals(99.0, recentMoreThanSize[99]);
        assertEquals(0, buffer.getRecentStartOffset(150));
    }

    @Test
    void testCapacityGrowth() {
        SignalBuffer buffer = new SignalBuffer(16);
        for (int i = 0; i < 50000; i++) {
            buffer.append(i * 0.1);
        }
        assertEquals(50000, buffer.size());
        assertEquals(0.0, buffer.get(0), 1e-9);
        assertEquals(4999.9, buffer.get(49999), 1e-9);

        buffer.clear();
        assertEquals(0, buffer.size());
    }
}
