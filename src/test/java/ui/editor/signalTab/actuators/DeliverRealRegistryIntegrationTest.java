package ui.editor.signalTab.actuators;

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

public class DeliverRealRegistryIntegrationTest {

    @Test
    void testAudioActuatorAndRegistryDelivery() {
        AudioActuatorOutput audioActuator = new AudioActuatorOutput();
        assertEquals(AudioActuatorOutput.DeliveryMode.LIVE_MIC_PASSTHROUGH, audioActuator.getDeliveryMode());

        audioActuator.setDeliveryMode(AudioActuatorOutput.DeliveryMode.SIGNAL_PLAYBACK);
        assertEquals(AudioActuatorOutput.DeliveryMode.SIGNAL_PLAYBACK, audioActuator.getDeliveryMode());

        // Simulate delivered physical samples
        double[] driveData = new double[600];
        for (int i = 0; i < driveData.length; i++) {
            driveData[i] = Math.sin(2.0 * Math.PI * 440.0 * (i / 16000.0)) * 500.0;
        }

        Signal deliveredSignal = new Signal("Speaker Tone 440Hz Output", 16000.0, driveData, "mV", false);
        assertNotNull(deliveredSignal);
        assertEquals("Speaker Tone 440Hz Output", deliveredSignal.name());
        assertEquals(600, deliveredSignal.length());
        assertEquals(16000.0, deliveredSignal.sampleRate());
        assertEquals("mV", deliveredSignal.unit());

        // Publish into Actuator / Real bucket
        SignalRegistry.add(Domain.ACTUATOR, Source.REAL, deliveredSignal);
        List<Signal> actuatorRealList = SignalRegistry.list(Domain.ACTUATOR, Source.REAL);
        assertTrue(actuatorRealList.contains(deliveredSignal));

        // Cleanup
        SignalRegistry.remove(Domain.ACTUATOR, Source.REAL, deliveredSignal);
        assertFalse(SignalRegistry.list(Domain.ACTUATOR, Source.REAL).contains(deliveredSignal));
    }

    @Test
    void testEndToEndSensorMicToActuatorSpeakerPipeline() {
        // Step 1: Ingest simulated Mic Sensor signal in Feed Real
        double rate = 8000.0;
        double[] micSamples = new double[800];
        for (int i = 0; i < 800; i++) {
            micSamples[i] = Math.sin(2 * Math.PI * 100 * (i / rate)) * 120.0; // Voice signal
        }
        Signal micInput = new Signal("Live Mic Voice Ingestion", rate, micSamples, "mV", false);
        SignalRegistry.add(Domain.SENSOR, Source.REAL, micInput);
        assertTrue(SignalRegistry.list(Domain.SENSOR, Source.REAL).contains(micInput));

        // Step 2: Route into Deliver Real Speaker Actuator
        AudioActuatorOutput actuator = new AudioActuatorOutput();
        actuator.setSignalToDeliver(micInput);
        assertEquals(micInput, actuator.getCurrentSignal());
        assertEquals(8000, actuator.getSampleRate());

        // Step 3: Publish delivered trace into ACTUATOR / REAL
        Signal speakerDelivered = new Signal("Physical Speaker Output Line", rate, micSamples, "mV", false);
        SignalRegistry.add(Domain.ACTUATOR, Source.REAL, speakerDelivered);
        assertTrue(SignalRegistry.list(Domain.ACTUATOR, Source.REAL).contains(speakerDelivered));

        // Clean up
        SignalRegistry.remove(Domain.SENSOR, Source.REAL, micInput);
        SignalRegistry.remove(Domain.ACTUATOR, Source.REAL, speakerDelivered);
    }

    @Test
    void testActuatorTypeProperties() {
        assertEquals("Speaker / Audio DAC Output", RealActuatorType.SPEAKER_PLAYBACK.getDisplayName());
        assertEquals("Live Mic-to-Speaker Passthrough", RealActuatorType.MIC_TO_SPEAKER_PASSTHROUGH.getDisplayName());
        assertEquals("🔊", RealActuatorType.SPEAKER_PLAYBACK.getIconGlyph());
        assertEquals("🎙➔🔊", RealActuatorType.MIC_TO_SPEAKER_PASSTHROUGH.getIconGlyph());
        assertEquals("mV", RealActuatorType.SPEAKER_PLAYBACK.getDefaultUnit());
    }

    @Test
    void testAudioDenoiseFilterRemovesDcOffsetAndReducesNoise() {
        ui.editor.signalTab.real.AudioDenoiseFilter filter = new ui.editor.signalTab.real.AudioDenoiseFilter();

        // Feed constant DC offset + small noise floor
        double[] noisy = new double[200];
        for (int i = 0; i < noisy.length; i++) {
            noisy[i] = 50.0 + 2.0 * Math.sin(2.0 * Math.PI * 1000.0 * (i / 16000.0)); // 50mV DC bias + noise
        }

        double[] cleaned = ui.editor.signalTab.real.AudioDenoiseFilter.filterBatch(noisy, 16000.0);
        assertNotNull(cleaned);
        assertEquals(200, cleaned.length);

        // After settling, DC bias must be stripped and background noise attenuated
        double lastSample = Math.abs(cleaned[cleaned.length - 1]);
        assertTrue(lastSample < 5.0, "DC offset and noise floor must be attenuated below 5mV by filter");
    }
}
