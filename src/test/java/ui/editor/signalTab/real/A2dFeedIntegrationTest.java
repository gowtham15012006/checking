package ui.editor.signalTab.real;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ui.editor.signalTab.generators.ArtificialSignalGenerator;
import ui.editor.signalTab.generators.SignalParameters;
import ui.editor.signalTab.generators.SignalType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class A2dFeedIntegrationTest {

    @Test
    @DisplayName("Verify SensorDetector reports A2D_CONVERTER operational")
    void testA2dSourceDetector() {
        SourceAvailability avail = SensorDetector.detect(RealSourceType.A2D_CONVERTER);
        assertNotNull(avail);
        assertTrue(avail.isOperational());
        assertFalse(avail.detectedDevices().isEmpty());
    }

    @Test
    @DisplayName("Verify A2dSignalSource bidirectional sync, acquisition, and ring buffer storage")
    void testA2dSignalSourceAcquisition() throws Exception {
        try (A2dSignalSource src = new A2dSignalSource(8, 0.0f, 5.0f, 3.0f, 50.0, 0.12, true, 64)) {
            assertEquals(RealSourceType.A2D_CONVERTER, src.getSourceType());
            assertEquals("counts", src.getUnit());
            assertEquals(153L, src.getLastDigitalCode());

            // Test bidirectional update via digital code -> voltage
            src.setTargetDigitalCode(204L);
            assertEquals(4.0f, src.getTargetVoltage(), 0.02f);

            // Return to 3.0V (code 153) before capture
            src.setTargetVoltage(3.0f);
            assertEquals(153L, src.getLastDigitalCode());

            List<Double> samples = new ArrayList<>();
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> errorRef = new AtomicReference<>();

            src.start(
                    (t, val) -> {
                        synchronized (samples) {
                            samples.add(val);
                        }
                    },
                    new RealSignalSource.StatusListener() {
                        @Override
                        public void onStatus(String msg) {}

                        @Override
                        public void onComplete() {
                            latch.countDown();
                        }

                        @Override
                        public void onError(String err) {
                            errorRef.set(err);
                            latch.countDown();
                        }
                    }
            );

            assertTrue(latch.await(10, TimeUnit.SECONDS), "A2D timed acquisition should complete");
            assertNull(errorRef.get());
            src.stop();

            synchronized (samples) {
                assertFalse(samples.isEmpty(), "Samples should be acquired");
                for (double s : samples) {
                    assertEquals(153.0, s, 1e-4);
                }
            }

            assertTrue(src.getRingBuffer().size() > 0, "C++ CompactSignalRingBuffer must retain samples");
        }
    }

    @Test
    @DisplayName("Verify Feed Artificial A2D quantization (voltage & uint32 codes)")
    void testFeedArtificialA2dQuantization() throws Exception {
        // 1. Quantized Voltage mode
        SignalParameters voltParams = new SignalParameters();
        voltParams.setSignalType(SignalType.RAMP);
        voltParams.setSignalName("Test_A2D_Ramp_V");
        voltParams.setSampleRate(100.0);
        voltParams.setDuration(1.0);
        voltParams.setRampStart(0.0);
        voltParams.setRampEnd(5.0);
        voltParams.setRampDuration(1.0);
        voltParams.setA2dEnabled(true);
        voltParams.setA2dBitDepth(8);
        voltParams.setA2dVMin(0.0f);
        voltParams.setA2dVMax(5.0f);
        voltParams.setA2dOutputDigitalCodes(false);

        var voltRes = ArtificialSignalGenerator.generate(voltParams);
        assertEquals(100, voltRes.samples().length);
        assertEquals(0.0, voltRes.samples()[0], 1e-3);
        assertTrue(voltRes.samples()[99] <= 5.0 + 1e-3);

        // 2. Digital Codes (uint32) mode
        voltParams.setA2dOutputDigitalCodes(true);
        var codeRes = ArtificialSignalGenerator.generate(voltParams);
        assertEquals(100, codeRes.samples().length);
        assertEquals(0.0, codeRes.samples()[0], 1e-4);
        assertTrue(codeRes.samples()[50] >= 120.0 && codeRes.samples()[50] <= 135.0,
                "Midpoint of 0..5V ramp should map near half-scale (~128), got " + codeRes.samples()[50]);
        assertTrue(codeRes.samples()[99] >= 245.0 && codeRes.samples()[99] <= 255.0);

        // 3. Low bit-depth (3-bit) quantization produces <= 8 distinct steps (0..7)
        SignalParameters lowBitParams = new SignalParameters();
        lowBitParams.setSignalType(SignalType.RAMP);
        lowBitParams.setSignalName("Test_A2D_3Bit");
        lowBitParams.setSampleRate(100.0);
        lowBitParams.setDuration(1.0);
        lowBitParams.setRampStart(0.0);
        lowBitParams.setRampEnd(5.0);
        lowBitParams.setRampDuration(1.0);
        lowBitParams.setA2dEnabled(true);
        lowBitParams.setA2dBitDepth(3);
        lowBitParams.setA2dVMin(0.0f);
        lowBitParams.setA2dVMax(5.0f);
        lowBitParams.setA2dOutputDigitalCodes(true);

        var lowBitRes = ArtificialSignalGenerator.generate(lowBitParams);
        assertEquals(100, lowBitRes.samples().length);
        long distinctCodes = java.util.Arrays.stream(lowBitRes.samples())
                .mapToLong(Math::round)
                .distinct()
                .count();
        assertTrue(distinctCodes <= 8 && distinctCodes >= 2,
                "3-bit A2D ramp must quantize into <= 8 levels, got " + distinctCodes);
        assertEquals(7.0, lowBitRes.samples()[99], 1e-4);

        // 4. Slider Value mode (Voltage and Digital uint32) drives output from slider
        lowBitParams.setA2dUseSliderValue(true);
        lowBitParams.setA2dSliderVoltage(2.5f); // round(2.5/5 * 7) = 4 -> 4/7 * 5 ≈ 2.857V
        lowBitParams.setA2dOutputDigitalCodes(true);
        var sliderCodeRes = ArtificialSignalGenerator.generate(lowBitParams);
        for (double s : sliderCodeRes.samples()) {
            assertEquals(4.0, s, 1e-4);
        }

        lowBitParams.setA2dOutputDigitalCodes(false);
        var sliderVoltRes = ArtificialSignalGenerator.generate(lowBitParams);
        double expectedQuantizedV = (4.0 / 7.0) * 5.0;
        for (double s : sliderVoltRes.samples()) {
            assertEquals(expectedQuantizedV, s, 0.01);
        }
    }
}
