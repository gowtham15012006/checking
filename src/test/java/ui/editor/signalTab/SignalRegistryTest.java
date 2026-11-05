package ui.editor.signalTab;

import org.junit.jupiter.api.Test;
import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.outputs.Hdf5BinaryReader;
import ui.editor.signalTab.outputs.Hdf5BinaryWriter;

import static org.junit.jupiter.api.Assertions.*;

public class SignalRegistryTest {

    @Test
    public void testSignalMetadataAndId() {
        double[] samples = new double[]{1.0, 2.0, 3.0};
        Signal signal = new Signal(
                "SIG-999",
                "Custom_Sine",
                "Sine Wave",
                "ARTIFICIAL",
                100.0,
                samples,
                "V",
                false,
                1.0,
                5.0,
                "2026-09-11 12:00:00"
        );

        assertEquals("SIG-999", signal.id());
        assertEquals("Custom_Sine", signal.name());
        assertEquals("Sine Wave", signal.signalType());
        assertEquals("ARTIFICIAL", signal.sourceType());
        assertEquals(100.0, signal.sampleRate());
        assertEquals(3, signal.length());
        assertEquals("V", signal.unit());
        assertFalse(signal.isSample());
        assertEquals(1.0, signal.amplitude());
        assertEquals(5.0, signal.frequency());
        assertEquals("2026-09-11 12:00:00", signal.creationTime());
    }

    @Test
    public void testBackwardCompatibleConstructor() {
        double[] samples = new double[]{0.0, 1.0};
        Signal signal = new Signal("OldSignal", 50.0, samples, "mV", false);

        assertNotNull(signal.id());
        assertTrue(signal.id().startsWith("SIG-"));
        assertEquals("OldSignal", signal.name());
        assertEquals(50.0, signal.sampleRate());
        assertEquals("mV", signal.unit());
    }

    @Test
    public void testRegistryAddRemoveAndListener() {
        AtomicBoolean addedCalled = new AtomicBoolean(false);
        AtomicBoolean removedCalled = new AtomicBoolean(false);

        SignalRegistry.SignalRegistryListener listener = new SignalRegistry.SignalRegistryListener() {
            @Override
            public void onSignalAdded(Domain domain, Source source, Signal signal) {
                if ("ListenerTestSig".equals(signal.name())) {
                    addedCalled.set(true);
                }
            }

            @Override
            public void onSignalRemoved(Domain domain, Source source, Signal signal) {
                if ("ListenerTestSig".equals(signal.name())) {
                    removedCalled.set(true);
                }
            }
        };

        SignalRegistry.addRegistryListener(listener);

        Signal sig = new Signal("ListenerTestSig", 100.0, new double[]{1.0}, "V", false);
        SignalRegistry.add(Domain.SENSOR, Source.ARTIFICIAL, sig);

        assertTrue(addedCalled.get());
        List<Signal> list = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
        assertTrue(list.contains(sig));

        boolean removed = SignalRegistry.remove(Domain.SENSOR, Source.ARTIFICIAL, sig);
        assertTrue(removed);
        assertTrue(removedCalled.get());
        assertFalse(SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL).contains(sig));

        SignalRegistry.removeRegistryListener(listener);
    }

    @Test
    public void testDirectHdf5ExclusivePersistenceAndZeroRamSamples() {
        double[] raw = new double[]{ 10.5, 20.25, 30.125, 40.0625 };
        Signal sig = new Signal("ZeroRamTestSignal", 50.0, raw, "mV", false);

        // Add to registry (non-sample) -> triggers persistUserSignals()
        SignalRegistry.add(Domain.SENSOR, Source.REAL, sig);

        // 1. Verify it was converted to file-backed signal in-place
        assertTrue(sig.isFileBacked(), "Published signal must become file-backed");
        assertNotNull(sig.getHdf5File(), "HDF5 file must be set");
        assertTrue(sig.getHdf5File().exists(), "published_signals.h5 must exist on disk");

        // 2. Verify samples can still be read on-demand directly from HDF5
        assertEquals(4, sig.length());
        double[] streamed = sig.samples();
        assertNotNull(streamed);
        assertEquals(4, streamed.length);
        assertEquals(10.5, streamed[0], 1e-6);
        assertEquals(20.25, streamed[1], 1e-6);
        assertEquals(30.125, streamed[2], 1e-6);
        assertEquals(40.0625, streamed[3], 1e-6);

        // 3. Single sampleAt reads via hyperslab
        assertEquals(20.25, sig.sampleAt(1), 1e-6);

        // 4. Verify no .dat file exists or is needed
        java.io.File legacyDat = new java.io.File(System.getProperty("user.home"), ".astra_signals/signal_registry_persisted.dat");
        assertFalse(legacyDat.exists(), "Legacy .dat file must not exist - persistence is exclusively in HDF5");

        // Cleanup
        SignalRegistry.remove(Domain.SENSOR, Source.REAL, sig);
    }

    @Test
    public void testSignalDeletionPhysicallyRemovesDatasetFromHdf5() {
        double[] raw = new double[]{ 1.0, 2.0, 3.0, 4.0, 5.0 };
        Signal sig = new Signal("DeleteMeTest", 100.0, raw, "V", false);

        // 1. Add to registry -> persisted to HDF5
        SignalRegistry.add(Domain.SENSOR, Source.REAL, sig);
        assertTrue(sig.isFileBacked(), "Signal should be file-backed");
        File h5File = sig.getHdf5File();
        assertNotNull(h5File, "HDF5 file must not be null");
        assertTrue(h5File.exists(), "HDF5 file must exist");
        String dsetPath = sig.getHdf5DatasetPath();
        assertNotNull(dsetPath, "Dataset path must not be null");

        // Verify dataset exists in HDF5 before deletion
        long fileId = hdf.hdf5lib.H5.H5Fopen(h5File.getAbsolutePath(), hdf.hdf5lib.HDF5Constants.H5F_ACC_RDONLY, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        assertTrue(fileId >= 0, "File open should succeed");
        boolean existsBefore = hdf.hdf5lib.H5.H5Lexists(fileId, dsetPath, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        hdf.hdf5lib.H5.H5Fclose(fileId);
        assertTrue(existsBefore, "Dataset must exist in HDF5 before removal");

        // 2. Remove from registry
        boolean removed = SignalRegistry.remove(Domain.SENSOR, Source.REAL, sig);
        assertTrue(removed, "Signal should be removed from registry");

        // 3. Verify dataset is physically removed from HDF5 file
        fileId = hdf.hdf5lib.H5.H5Fopen(h5File.getAbsolutePath(), hdf.hdf5lib.HDF5Constants.H5F_ACC_RDONLY, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        assertTrue(fileId >= 0, "File open should succeed");
        boolean existsAfter = hdf.hdf5lib.H5.H5Lexists(fileId, dsetPath, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        hdf.hdf5lib.H5.H5Fclose(fileId);
        assertFalse(existsAfter, "Dataset must be physically deleted from HDF5 file via H5Ldelete");
    }

    @Test
    public void testDirectDeletionOnExistingFile() {
        File f = new File("published_signals.h5");
        assertTrue(f.exists(), "published_signals.h5 must exist");

        Signal testSig = new Signal("Test-Direct-Del", "Direct Delete Sensor", "Analog Voltage", "REAL",
                100.0, new double[]{1.0, 2.0, 3.0}, "degC", false, 5.0, 0.5, "2026-10-05 10:15:00",
                "Thermocouple ADC", "Active");

        SignalRegistry.add(Domain.SENSOR, Source.REAL, testSig);

        // Verify dataset exists before direct deleteSignal
        long fileId = hdf.hdf5lib.H5.H5Fopen(f.getAbsolutePath(), hdf.hdf5lib.HDF5Constants.H5F_ACC_RDONLY, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        boolean existsBefore = hdf.hdf5lib.H5.H5Lexists(fileId, "/sensor/real/Test-Direct-Del - Direct Delete Sensor", hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        hdf.hdf5lib.H5.H5Fclose(fileId);
        assertTrue(existsBefore, "Dataset must exist in HDF5 before deletion");

        // Delete using deleteSignal directly
        boolean res = Hdf5BinaryWriter.deleteSignal(f, Domain.SENSOR, Source.REAL, testSig);
        assertTrue(res, "Direct deletion should return true");

        // Verify dataset is gone
        fileId = hdf.hdf5lib.H5.H5Fopen(f.getAbsolutePath(), hdf.hdf5lib.HDF5Constants.H5F_ACC_RDONLY, hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        boolean existsAfter = hdf.hdf5lib.H5.H5Lexists(fileId, "/sensor/real/Test-Direct-Del - Direct Delete Sensor", hdf.hdf5lib.HDF5Constants.H5P_DEFAULT);
        hdf.hdf5lib.H5.H5Fclose(fileId);
        assertFalse(existsAfter, "Test-Direct-Del should no longer exist in HDF5 file");

        // Cleanup from registry
        SignalRegistry.remove(Domain.SENSOR, Source.REAL, testSig);
    }

    @Test
    public void testInspectCurrentHdf5Files() {
        File[] files = new File[]{
            new File("published_signals.h5"),
            new File("../published_signals.h5"),
            new File("Signals_Base/published_signals.h5")
        };
        for (File f : files) {
            if (f.exists()) {
                System.out.println("=== Inspecting file: " + f.getAbsolutePath() + " (size: " + f.length() + " bytes) ===");
                for (Domain d : Domain.values()) {
                    for (Source s : Source.values()) {
                        List<Signal> list = Hdf5BinaryReader.readSignalsForBucket(f, d, s);
                        for (Signal sig : list) {
                            System.out.println("  Found in " + d + "/" + s + ": " + sig.id() + " - " + sig.name() + " (" + sig.length() + " samples)");
                        }
                    }
                }
            }
        }
    }

    @Test
    public void testDeleteSignalBySeparateInstanceMatchingIdOrName() {
        Signal original = new Signal("SIG-888", "Custom Actuator Pulse", "Pulse", "ARTIFICIAL",
                100.0, new double[]{1.0, 2.0, 3.0, 4.0}, "V", false, 5.0, 1.0, "2026-10-20 12:00:00");
        SignalRegistry.add(Domain.ACTUATOR, Source.ARTIFICIAL, original);

        File primaryFile = SignalRegistry.getPrimaryHdf5File();
        assertTrue(primaryFile.exists());

        // Verify it was persisted
        List<Signal> listBefore = Hdf5BinaryReader.readSignalsForBucket(primaryFile, Domain.ACTUATOR, Source.ARTIFICIAL);
        assertTrue(listBefore.stream().anyMatch(s -> "SIG-888".equals(s.id()) || "Custom Actuator Pulse".equals(s.name())));

        // Create a separate instance with only ID/Name (no samples array or HDF5 metadata)
        Signal separateInstance = new Signal("SIG-888", "Custom Actuator Pulse", "Pulse", "ARTIFICIAL",
                100.0, new double[0], "V", false, null, null, null);

        // Remove using separate instance
        boolean removed = SignalRegistry.remove(Domain.ACTUATOR, Source.ARTIFICIAL, separateInstance);
        assertTrue(removed, "SignalRegistry.remove must succeed when given a separate instance matching ID");

        // Verify dataset is deleted from HDF5 file
        List<Signal> listAfter = Hdf5BinaryReader.readSignalsForBucket(primaryFile, Domain.ACTUATOR, Source.ARTIFICIAL);
        assertFalse(listAfter.stream().anyMatch(s -> "SIG-888".equals(s.id()) || "Custom Actuator Pulse".equals(s.name())),
                "Dataset must be deleted from HDF5 file when deleted via separate instance");
    }
}
