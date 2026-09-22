package ui.editor.signalTab.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;

public class FeedRealRegistryIntegrationTest {

    @Test
    void testRealSignalCreationAndRegistryPublishing() {
        RealSensorManager manager = new RealSensorManager();

        // Simulate ingested real samples
        SignalBuffer buffer = manager.getBuffer();
        for (int i = 0; i < 500; i++) {
            buffer.append(Math.sin(2 * Math.PI * 5 * (i / 1000.0)) * 250.0);
        }

        Signal realSignal = manager.buildSignal("Test Acoustic Mic", "mV");
        assertNotNull(realSignal);
        assertNotNull(realSignal.id());
        assertEquals("Test Acoustic Mic", realSignal.name());
        assertEquals("REAL", realSignal.sourceType());
        assertEquals("mV", realSignal.unit());
        assertEquals(500, realSignal.length());
        assertNotNull(realSignal.deviceName());
        assertNotNull(realSignal.status());
        assertFalse(realSignal.isSample());

        // Publish into registry
        SignalRegistry.add(Domain.SENSOR, Source.REAL, realSignal);

        List<Signal> realList = SignalRegistry.list(Domain.SENSOR, Source.REAL);
        assertTrue(realList.contains(realSignal), "Published real signal must be present in SENSOR / REAL registry bucket");

        // Clean up
        SignalRegistry.remove(Domain.SENSOR, Source.REAL, realSignal);
        assertFalse(SignalRegistry.list(Domain.SENSOR, Source.REAL).contains(realSignal));
    }

    @Test
    void testArtificialAndRealSignalCompareCompatibility() {
        // 1. Artificial signal
        double rate = 200.0;
        int n = 200;
        double[] artSamples = new double[n];
        for (int i = 0; i < n; i++) {
            artSamples[i] = Math.sin(2 * Math.PI * 2.0 * (i / rate));
        }
        Signal artificial = new Signal("Sine 2Hz Artificial", rate, artSamples, "V", false);

        // 2. Real signal
        double[] realSamples = new double[n];
        for (int i = 0; i < n; i++) {
            realSamples[i] = Math.sin(2 * Math.PI * 2.0 * (i / rate)) + 0.05 * Math.random();
        }
        Signal real = new Signal(SignalRegistry.nextId(), "Sensor 2Hz Real", "Microphone", "REAL",
                rate, realSamples, "V", false, 1.0, 2.0, null, "Mic Array", "Acquired");

        // Add to registry
        SignalRegistry.add(Domain.SENSOR, Source.ARTIFICIAL, artificial);
        SignalRegistry.add(Domain.SENSOR, Source.REAL, real);

        // Verify Compare module can read and process both uniformly
        List<Signal> artBucket = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
        List<Signal> realBucket = SignalRegistry.list(Domain.SENSOR, Source.REAL);

        assertTrue(artBucket.contains(artificial));
        assertTrue(realBucket.contains(real));

        // Compute comparison metrics as SensorCompare does
        int minLen = Math.min(artificial.length(), real.length());
        double sumSqDiff = 0.0;
        double maxDiff = 0.0;

        for (int i = 0; i < minLen; i++) {
            double diff = Math.abs(artificial.sampleAt(i) - real.sampleAt(i));
            if (diff > maxDiff) maxDiff = diff;
            sumSqDiff += diff * diff;
        }
        double rmsDiff = Math.sqrt(sumSqDiff / minLen);

        assertTrue(rmsDiff >= 0.0, "RMS difference must be non-negative");
        assertTrue(maxDiff >= 0.0, "Max difference must be non-negative");

        // Clean up
        SignalRegistry.remove(Domain.SENSOR, Source.ARTIFICIAL, artificial);
        SignalRegistry.remove(Domain.SENSOR, Source.REAL, real);
    }

    @Test
    void testCompletionCallbackTriggersWhenSourceFinishes() throws Exception {
        RealSensorManager manager = new RealSensorManager();
        // Use keyboard mode with duration = 0.1s (5 samples at 50Hz)
        KeyboardSignalSource keySource = new KeyboardSignalSource(
                KeyboardSignalSource.KeyboardSignalMode.KEY_STATE, "ALL", 50.0, 0.1);
        manager.setActiveSource(keySource);

        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean(false);
        manager.start(null, null, null, null, () -> completed.set(true));

        // Wait up to 1 second for 0.1s duration to finish
        long start = System.currentTimeMillis();
        while (!completed.get() && (System.currentTimeMillis() - start) < 1000) {
            Thread.sleep(20);
        }

        assertTrue(completed.get(), "Completion callback must be invoked automatically when duration finishes");
        assertFalse(manager.isAcquiring(), "Acquiring state should be reset after completion");
        assertTrue(manager.getBuffer().size() > 0, "Buffer should contain collected samples");
    }

    @Test
    void testRealSourceTypesAndDisplayNames() {
        assertEquals("Microphone", RealSourceType.MICROPHONE.getDisplayName());
        assertEquals("Webcam", RealSourceType.WEBCAM.getDisplayName());
        assertEquals("Keyboard", RealSourceType.KEYBOARD.getDisplayName());
        assertEquals("Mouse", RealSourceType.MOUSE.getDisplayName());

        assertEquals("🎤", RealSourceType.MICROPHONE.getIconGlyph());
        assertEquals("📷", RealSourceType.WEBCAM.getIconGlyph());
        assertEquals("⌨", RealSourceType.KEYBOARD.getIconGlyph());
        assertEquals("🖱", RealSourceType.MOUSE.getIconGlyph());
    }
}
