package ui.editor.signalTab;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;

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
}
