package ui.editor.signalTab.actuators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.generators.ArtificialSignalGenerator;
import ui.editor.signalTab.generators.SignalParameters;
import ui.editor.signalTab.generators.SignalType;

public class DeliverArtificialRegistryIntegrationTest {

    @BeforeEach
    void setUp() {
        if (SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL).size() < 3) {
            SignalRegistry.resetAndSeedRegistry();
        }
    }

    @Test
    void testDeliverArtificialActuatorGenerationAndRegistration() throws Exception {
        // Synthesize an artificial actuator signal (e.g. Ramp drive command)
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.RAMP);
        params.setSignalName("Actuator Ramp Drive");
        params.setAmplitude(5.0);
        params.setFrequency(2.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);
        params.setUnit("V");

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertNotNull(result);
        assertEquals(100, result.samples().length);

        Signal signal = result.toSignal();
        assertNotNull(signal);
        assertEquals("Actuator Ramp Drive", signal.name());

        // Register under ACTUATOR / ARTIFICIAL
        SignalRegistry.add(Domain.ACTUATOR, Source.ARTIFICIAL, signal);
        List<Signal> actuatorArtList = SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL);
        assertTrue(actuatorArtList.contains(signal));

        // Verify retrieval and cleanup
        boolean removed = SignalRegistry.remove(Domain.ACTUATOR, Source.ARTIFICIAL, signal);
        assertTrue(removed);
        assertFalse(SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL).contains(signal));
    }

    @Test
    void testActuatorArtificialSeedListNotEmpty() {
        List<Signal> seedList = SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL);
        assertNotNull(seedList);
        assertTrue(seedList.size() >= 3, "Actuator artificial list should contain at least initial demo signals");
    }

    @Test
    void testActuatorArtificialPersistenceAndDeletionInHdf5() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.SINE);
        params.setSignalName("Actuator Persist Test");
        params.setAmplitude(2.5);
        params.setFrequency(4.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);
        params.setUnit("V");

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        Signal signal = result.toSignal();

        // 1. Add to registry
        SignalRegistry.add(Domain.ACTUATOR, Source.ARTIFICIAL, signal);
        assertTrue(SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL).contains(signal));

        // 2. Verify persisted in primary HDF5 file
        java.io.File h5File = SignalRegistry.getPrimaryHdf5File();
        assertTrue(h5File.exists() && h5File.length() > 0);

        List<Signal> fromH5 = ui.editor.signalTab.outputs.Hdf5BinaryReader.readSignalsForBucket(
                h5File, Domain.ACTUATOR, Source.ARTIFICIAL);
        boolean inH5 = fromH5.stream().anyMatch(s -> s.id().equals(signal.id()) || s.name().equals(signal.name()));
        assertTrue(inH5, "Signal must be found in HDF5 file after add");

        // 3. Remove signal
        boolean removed = SignalRegistry.remove(Domain.ACTUATOR, Source.ARTIFICIAL, signal);
        assertTrue(removed);

        // 4. Verify removed from HDF5 file as well
        List<Signal> afterDeleteFromH5 = ui.editor.signalTab.outputs.Hdf5BinaryReader.readSignalsForBucket(
                h5File, Domain.ACTUATOR, Source.ARTIFICIAL);
        boolean stillInH5 = afterDeleteFromH5.stream().anyMatch(s -> s.id().equals(signal.id()));
        assertFalse(stillInH5, "Signal must be deleted from HDF5 file after remove");
    }
}
