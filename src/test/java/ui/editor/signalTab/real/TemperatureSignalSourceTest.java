package ui.editor.signalTab.real;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ui.editor.signalTab.nativebridge.NativeSignalBridge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TemperatureSignalSourceTest {

    @Test
    @DisplayName("Verify SimSensor ACPI thermal zone simulation step")
    void testSimSensorStep() {
        double ambient = 25.0;
        double current = 25.0;
        double heatLoad = 20.0; // Watts
        double rth = 2.0;       // °C/W
        double cth = 50.0;      // J/°C
        double dt = 0.1;

        // One step under load should increase temperature
        double next = NativeSignalBridge.stepSimSensor(current, ambient, heatLoad, rth, cth, dt, false, false);
        assertTrue(next > current, "Temperature must rise with heat load applied: " + next);

        // When fan is active, cooling rate is enhanced
        double cooled = NativeSignalBridge.stepSimSensor(80.0, ambient, heatLoad, rth, cth, dt, true, true);
        double uncooled = NativeSignalBridge.stepSimSensor(80.0, ambient, heatLoad, rth, cth, dt, false, false);
        assertTrue(cooled < uncooled, "Active fan cooling + throttling must reduce temperature faster than uncooled state");
    }

    @Test
    @DisplayName("Verify TemperatureUnit conversion methods")
    void testTemperatureUnits() {
        TemperatureSignalSource.TemperatureUnit c = TemperatureSignalSource.TemperatureUnit.CELSIUS;
        TemperatureSignalSource.TemperatureUnit f = TemperatureSignalSource.TemperatureUnit.FAHRENHEIT;
        TemperatureSignalSource.TemperatureUnit k = TemperatureSignalSource.TemperatureUnit.KELVIN;
        TemperatureSignalSource.TemperatureUnit dk = TemperatureSignalSource.TemperatureUnit.DECI_KELVIN;

        assertEquals(0.0, c.fromCelsius(0.0), 1e-5);
        assertEquals(32.0, f.fromCelsius(0.0), 1e-5);
        assertEquals(212.0, f.fromCelsius(100.0), 1e-5);
        assertEquals(273.15, k.fromCelsius(0.0), 1e-5);
        assertEquals(2981.0, dk.fromCelsius(25.0), 1.0); // 298.15K ~ 2981 dK
    }

    @Test
    @DisplayName("Verify SimSensor Acquisition Lifecycle and Telemetry Stream")
    void testSimSensorAcquisition() throws Exception {
        TemperatureSignalSource src = new TemperatureSignalSource(
                TemperatureSignalSource.SensorModel.SIMSENSOR_THERMAL_ZONE,
                24.0, 20.0, 50.0,
                TemperatureSignalSource.TemperatureUnit.CELSIUS,
                0.1 // 0.1 sec timed duration (5 samples)
        );

        assertEquals(RealSourceType.TEMPERATURE_SENSOR, src.getSourceType());
        assertTrue(src.checkAvailability().isOperational());

        List<Double> samples = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<String> errorRef = new java.util.concurrent.atomic.AtomicReference<>();

        src.start(
                (timeSec, val) -> {
                    synchronized (samples) {
                        samples.add(val);
                    }
                },
                new RealSignalSource.StatusListener() {
                    @Override
                    public void onStatus(String statusMessage) {}
                    @Override
                    public void onComplete() {
                        latch.countDown();
                    }
                    @Override
                    public void onError(String errorMessage) {
                        errorRef.set(errorMessage);
                        latch.countDown();
                    }
                }
        );

        assertTrue(src.isRunning(), "Source should be in running state");

        boolean finished = latch.await(10, TimeUnit.SECONDS);
        assertNull(errorRef.get(), "No error should occur during acquisition: " + errorRef.get());
        assertTrue(finished, "Timed acquisition should complete within timeout");

        src.stop();
        assertFalse(src.isRunning(), "Source should stop running");

        synchronized (samples) {
            assertFalse(samples.isEmpty(), "Samples must have been acquired");
            for (Double s : samples) {
                assertTrue(s > 10.0 && s < 120.0, "Sample should be a valid thermal reading: " + s);
            }
        }
    }

    @Test
    @DisplayName("Verify SensorDetector detects TEMPERATURE_SENSOR")
    void testSensorDetectorRegistration() {
        SourceAvailability avail = SensorDetector.detect(RealSourceType.TEMPERATURE_SENSOR);
        assertNotNull(avail);
        assertTrue(avail.isOperational());
        assertTrue(avail.detectedDevices().contains("SimSensor (Windows Thermal Model)"));
    }

    @Test
    @DisplayName("Verify customizable temperature thresholds (Throttle, Fan, Hot) and defaults")
    void testCustomThresholdsAndDefaults() {
        TemperatureSignalSource src = new TemperatureSignalSource();

        // 1. Check default values
        assertEquals(55.0, src.getPassiveTripC(), 1e-5, "Default throttle threshold should be 55.0°C");
        assertEquals(70.0, src.getActiveTripC(), 1e-5, "Default active fan threshold should be 70.0°C");
        assertEquals(85.0, src.getHotTripC(), 1e-5, "Default hot threshold should be 85.0°C");

        // 2. Set custom threshold values
        src.setPassiveTripC(62.0);
        src.setActiveTripC(78.0);
        src.setHotTripC(92.0);

        assertEquals(62.0, src.getPassiveTripC(), 1e-5);
        assertEquals(78.0, src.getActiveTripC(), 1e-5);
        assertEquals(92.0, src.getHotTripC(), 1e-5);

        // 3. Test direct temperature override and trip badge state updates
        src.setCurrentTempC(25.0);
        assertEquals(25.0, src.getCurrentTempC(), 1e-5);
        assertFalse(src.isFanActive(), "Fan should be OFF at 25°C");
        assertFalse(src.isThrottled(), "Throttle should be OFF at 25°C");
        assertFalse(src.isHotAlert(), "Hot alert should be OFF at 25°C");

        src.setCurrentTempC(65.0); // Above passiveTrip (62.0), below activeTrip (78.0)
        assertTrue(src.isThrottled(), "Throttle should be ON at 65°C");
        assertFalse(src.isFanActive(), "Fan should still be OFF at 65°C");

        src.setCurrentTempC(80.0); // Above activeTrip (78.0)
        assertTrue(src.isFanActive(), "Fan should be ON at 80°C");
        assertFalse(src.isHotAlert(), "Hot alert should be OFF at 80°C (<92°C)");

        src.setCurrentTempC(95.0); // Above hotTrip (92.0)
        assertTrue(src.isHotAlert(), "Hot alert should be ON at 95°C");
    }

    @Test
    @DisplayName("Verify that active cooling fan reliably decreases temperature under heavy thermal load")
    void testActiveCoolingFanEfficacy() {
        double ambient = 25.0;
        double current = 70.0;
        double stressHeat = 35.0; // Watts
        double rth = 2.2;
        double cth = 45.0;
        double dt = 0.1;

        // When fan is active and throttled, temperature MUST drop
        double cooled = NativeSignalBridge.stepSimSensor(current, ambient, stressHeat, rth, cth, dt, true, true);
        assertTrue(cooled < current, "Active cooling fan must drop temperature below initial 70.0°C: " + cooled);

        // Verify cooling rate is substantial (> 1.0°C per second)
        double dropPerSec = (current - cooled) * 10.0;
        assertTrue(dropPerSec > 1.0, "Cooling rate should be at least 1.0°C/s when fan is active, actual: " + dropPerSec);
    }
}
