package ui.editor.signalTab.outputs;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;

class Hdf5DataLoggerTest {

    private File tempH5File;

    @BeforeEach
    void setUp() throws Exception {
        tempH5File = File.createTempFile("test_signals_log_", ".h5");
        tempH5File.deleteOnExit();
    }

    @AfterEach
    void tearDown() {
        if (Hdf5DataLogger.isLoggingActive()) {
            Hdf5DataLogger.stopContinuousLogging();
        }
        if (tempH5File != null && tempH5File.exists()) {
            tempH5File.delete();
        }
    }

    @Test
    @DisplayName("Verify Export of All Registry Signals (Sensors & Actuators) to HDF5")
    void testExportAllRegistrySignals() throws Exception {
        // Ensure some signals exist in registry
        Signal testSensor = new Signal("Test-Sensor-1", "Temperature Sensor", "Analog Voltage", "REAL",
                100.0, new double[]{1.1, 2.2, 3.3, 4.4, 5.5}, "degC", false, 5.0, 0.5, "2026-10-05 10:15:00",
                "Thermocouple ADC", "Active");
        SignalRegistry.add(Domain.SENSOR, Source.REAL, testSensor);

        Signal testActuator = new Signal("Test-Actuator-1", "Servo Motor", "PWM Position", "REAL",
                50.0, new double[]{90.0, 95.0, 100.0, 105.0}, "deg", false, 180.0, 1.0, "2026-10-05 10:15:00",
                "COM3 Servo Driver", "Active");
        SignalRegistry.add(Domain.ACTUATOR, Source.REAL, testActuator);

        boolean exported = Hdf5DataLogger.exportAllRegistrySignals(tempH5File);
        assertTrue(exported, "HDF5 export should succeed");
        assertTrue(tempH5File.exists(), "Target HDF5 file must exist");
        assertTrue(tempH5File.length() > 0, "Target HDF5 file must not be empty");
    }

    @Test
    @DisplayName("Verify Continuous Live Streaming to HDF5")
    void testContinuousLiveStreaming() throws Exception {
        boolean started = Hdf5DataLogger.startContinuousLogging(tempH5File);
        assertTrue(started, "Continuous logger should start successfully");
        assertTrue(Hdf5DataLogger.isLoggingActive(), "Logger state must be active");

        Signal testSig = new Signal("Test-Live-Stream", 1000.0, new double[]{0.0}, "V", false);
        double[] chunk1 = new double[]{0.1, 0.2, 0.3, 0.4, 0.5};
        double[] chunk2 = new double[]{0.6, 0.7, 0.8, 0.9, 1.0};

        // Push continuous packets
        Hdf5DataLogger.logStream(Domain.SENSOR, Source.ARTIFICIAL, testSig, chunk1);
        Hdf5DataLogger.logStream(Domain.ACTUATOR, Source.REAL, testSig, chunk2);

        // Allow queue processor to consume
        Thread.sleep(300);

        Hdf5DataLogger.stopContinuousLogging();
        assertFalse(Hdf5DataLogger.isLoggingActive(), "Logger state must be stopped");
    }

    @Test
    @DisplayName("Verify Null and Boundary Error Handling")
    void testBoundaryHandling() {
        assertFalse(Hdf5DataLogger.exportAllRegistrySignals(null), "Null file export should return false");
        assertFalse(Hdf5DataLogger.startContinuousLogging(null), "Null file continuous logging should return false");

        // Logging while stopped should safely do nothing
        Hdf5DataLogger.logStream(Domain.SENSOR, Source.REAL, null, new double[]{1.0});
        Hdf5DataLogger.logStream(Domain.SENSOR, Source.REAL, new Signal("S", 100, new double[0], "V", false), null);
    }

    @Test
    @DisplayName("Verify Published Signals Binary HDF5 File Generation")
    void testPublishedSignalsGeneration() {
        File pubFile = new File("published_signals.h5");
        boolean ok = Hdf5BinaryWriter.writeAllSignals(pubFile);
        assertTrue(ok, "Writing published_signals.h5 should succeed");
        assertTrue(pubFile.exists(), "published_signals.h5 must exist on disk");
        assertTrue(pubFile.length() > 0, "published_signals.h5 must not be 0 bytes");

        // Also sync to parent if in subproject directory
        File parentPub = new File("../published_signals.h5");
        if (parentPub.getParentFile() != null && parentPub.getParentFile().exists()) {
            Hdf5BinaryWriter.writeAllSignals(parentPub);
        }
    }
}
