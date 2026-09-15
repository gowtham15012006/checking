package ui.editor.signalTab.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class SignalStatisticsTest {

    @Test
    void testEmptyArray() {
        SignalStatistics stats = SignalStatistics.calculate(new double[0], 100.0);
        assertEquals(0, stats.sampleCount());
        assertEquals(0.0, stats.min());
        assertEquals(0.0, stats.max());
        assertEquals(0.0, stats.mean());
        assertEquals(0.0, stats.rms());
    }

    @Test
    void testConstantSignal() {
        double[] samples = new double[]{5.0, 5.0, 5.0, 5.0};
        SignalStatistics stats = SignalStatistics.calculate(samples, 10.0);

        assertEquals(4, stats.sampleCount());
        assertEquals(5.0, stats.min(), 1e-9);
        assertEquals(5.0, stats.max(), 1e-9);
        assertEquals(5.0, stats.mean(), 1e-9);
        assertEquals(5.0, stats.rms(), 1e-9);
        assertEquals(0.0, stats.stdDev(), 1e-9);
        assertEquals(0.0, stats.peakToPeak(), 1e-9);
        assertEquals(0.4, stats.durationSec(), 1e-9);
    }

    @Test
    void testVaryingSignal() {
        double[] samples = new double[]{-2.0, 0.0, 2.0, 4.0};
        SignalStatistics stats = SignalStatistics.calculate(samples, 4.0);

        assertEquals(4, stats.sampleCount());
        assertEquals(-2.0, stats.min(), 1e-9);
        assertEquals(4.0, stats.max(), 1e-9);
        assertEquals(1.0, stats.mean(), 1e-9);
        assertEquals(6.0, stats.peakToPeak(), 1e-9);
        assertEquals(1.0, stats.durationSec(), 1e-9);
        // RMS = sqrt((-2^2 + 0^2 + 2^2 + 4^2)/4) = sqrt(24/4) = sqrt(6) ≈ 2.4495
        assertEquals(Math.sqrt(6.0), stats.rms(), 1e-4);
        assertTrue(stats.formatSummary("mV").contains("mV"));
    }
}
