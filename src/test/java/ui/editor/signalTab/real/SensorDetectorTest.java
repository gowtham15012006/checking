package ui.editor.signalTab.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

public class SensorDetectorTest {

    @Test
    void testDetectAllSources() {
        Map<RealSourceType, SourceAvailability> all = SensorDetector.detectAll();
        assertNotNull(all);
        assertEquals(RealSourceType.values().length, all.size());

        for (RealSourceType type : RealSourceType.values()) {
            SourceAvailability avail = all.get(type);
            assertNotNull(avail, "Availability for " + type + " should not be null");
            assertNotNull(avail.status());
            assertNotNull(avail.message());
        }
    }

    @Test
    void testStandardInputAvailability() {
        SourceAvailability kb = SensorDetector.detect(RealSourceType.KEYBOARD);
        assertEquals(SourceAvailability.Status.AVAILABLE, kb.status());

        SourceAvailability mouse = SensorDetector.detect(RealSourceType.MOUSE);
        assertEquals(SourceAvailability.Status.AVAILABLE, mouse.status());

        SourceAvailability tcp = SensorDetector.detect(RealSourceType.TCP_IP);
        assertEquals(SourceAvailability.Status.AVAILABLE, tcp.status());

        SourceAvailability csv = SensorDetector.detect(RealSourceType.CSV_REPLAY);
        assertEquals(SourceAvailability.Status.AVAILABLE, csv.status());
    }

    @Test
    void testUnsupportedAndMissingSensorsHonesty() {
        // Touchpad must not be faked
        SourceAvailability touchpad = SensorDetector.detect(RealSourceType.TOUCHPAD);
        assertEquals(SourceAvailability.Status.NOT_SUPPORTED, touchpad.status());
        assertFalse(touchpad.isOperational());

        // Environmental / Inertial sensors must not be faked
        SourceAvailability light = SensorDetector.detect(RealSourceType.AMBIENT_LIGHT);
        assertEquals(SourceAvailability.Status.NOT_DETECTED, light.status());
        assertFalse(light.isOperational());

        SourceAvailability accel = SensorDetector.detect(RealSourceType.ACCELEROMETER);
        assertEquals(SourceAvailability.Status.NOT_DETECTED, accel.status());

        SourceAvailability gyro = SensorDetector.detect(RealSourceType.GYROSCOPE);
        assertEquals(SourceAvailability.Status.NOT_DETECTED, gyro.status());

        SourceAvailability mag = SensorDetector.detect(RealSourceType.MAGNETOMETER);
        assertEquals(SourceAvailability.Status.NOT_DETECTED, mag.status());
    }
}
