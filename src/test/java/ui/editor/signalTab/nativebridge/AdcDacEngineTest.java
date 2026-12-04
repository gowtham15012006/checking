package ui.editor.signalTab.nativebridge;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ui.editor.signalTab.real.CompactSignalRingBuffer;

import static org.junit.jupiter.api.Assertions.*;

class AdcDacEngineTest {

    @Test
    @DisplayName("Verify native C++ engine availability")
    void testNativeLibraryLoaded() {
        assertTrue(NativeSignalBridge.isAvailable(), "astra_engine.dll should be loaded for native tests");
    }

    @Test
    @DisplayName("Verify 8-bit A2D & D2A bidirectional mapping (0V - 5V)")
    void test8BitBidirectionalMapping() {
        float vMin = 0.0f;
        float vMax = 5.0f;
        int bits = 8;

        assertEquals(0L, NativeSignalBridge.voltageToCodeUnsigned(0.0f, vMin, vMax, bits));
        assertEquals(51L, NativeSignalBridge.voltageToCodeUnsigned(1.0f, vMin, vMax, bits));
        assertEquals(102L, NativeSignalBridge.voltageToCodeUnsigned(2.0f, vMin, vMax, bits));
        assertEquals(153L, NativeSignalBridge.voltageToCodeUnsigned(3.0f, vMin, vMax, bits));
        assertEquals(204L, NativeSignalBridge.voltageToCodeUnsigned(4.0f, vMin, vMax, bits));
        assertEquals(255L, NativeSignalBridge.voltageToCodeUnsigned(5.0f, vMin, vMax, bits));

        assertEquals(0.0f, NativeSignalBridge.codeToVoltage(0L, vMin, vMax, bits), 1e-4f);
        assertEquals(1.0f, NativeSignalBridge.codeToVoltage(51L, vMin, vMax, bits), 1e-4f);
        assertEquals(3.0f, NativeSignalBridge.codeToVoltage(153L, vMin, vMax, bits), 1e-4f);
        assertEquals(5.0f, NativeSignalBridge.codeToVoltage(255L, vMin, vMax, bits), 1e-4f);
    }

    @Test
    @DisplayName("Verify 12-bit, 16-bit, and 32-bit unsigned ADC/DAC ranges and clamping")
    void testMultiResolutionAndClamping() {
        // Out-of-range clamping
        assertEquals(0L, NativeSignalBridge.voltageToCodeUnsigned(-2.0f, 0.0f, 3.3f, 12));
        assertEquals(4095L, NativeSignalBridge.voltageToCodeUnsigned(5.0f, 0.0f, 3.3f, 12));
        assertEquals(2048L, NativeSignalBridge.voltageToCodeUnsigned(1.65f, 0.0f, 3.3f, 12), 1L);

        // 16-bit bipolar (-10V to +10V) midpoint should map near 32768
        long mid16 = NativeSignalBridge.voltageToCodeUnsigned(0.0f, -10.0f, 10.0f, 16);
        assertTrue(Math.abs(mid16 - 32768L) <= 1L, "Expected ~32768 for 0V in [-10, +10] 16-bit, got " + mid16);
        assertEquals(65535L, NativeSignalBridge.voltageToCodeUnsigned(10.0f, -10.0f, 10.0f, 16));

        // 32-bit unsigned full scale (0xFFFFFFFF)
        assertEquals(4294967295L, NativeSignalBridge.voltageToCodeUnsigned(5.0f, 0.0f, 5.0f, 32));
        assertEquals(5.0f, NativeSignalBridge.codeToVoltage(4294967295L, 0.0f, 5.0f, 32), 1e-4f);
        assertEquals(2.5f, NativeSignalBridge.codeToVoltage(2147483648L, 0.0f, 5.0f, 32), 1e-3f);
    }

    @Test
    @DisplayName("Verify float32/uint32 batch array conversion and quantization")
    void testBatchArrayConversions() {
        float[] inputVoltages = {0.0f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f};
        int[] codes = NativeSignalBridge.convertVoltagesToCodes(inputVoltages, 0.0f, 5.0f, 8);
        assertArrayEquals(new int[]{0, 51, 102, 153, 204, 255}, codes);

        float[] reconstructed = NativeSignalBridge.convertCodesToVoltages(codes, 0.0f, 5.0f, 8);
        assertArrayEquals(inputVoltages, reconstructed, 1e-4f);

        float[] unquantized = {0.0f, 1.24f, 2.51f, 4.99f};
        float[] quantized = NativeSignalBridge.quantizeVoltages(unquantized, 0.0f, 5.0f, 8);
        assertEquals(unquantized.length, quantized.length);
        for (int i = 0; i < quantized.length; i++) {
            long qCode = NativeSignalBridge.voltageToCodeUnsigned(quantized[i], 0.0f, 5.0f, 8);
            assertEquals(quantized[i], NativeSignalBridge.codeToVoltage(qCode, 0.0f, 5.0f, 8), 1e-5f);
        }
    }

    @Test
    @DisplayName("Verify fixed-capacity C++ circular ring buffer wrap-around and memory bounds")
    void testCircularRingBuffer() {
        try (CompactSignalRingBuffer ring = new CompactSignalRingBuffer(16)) {
            assertTrue(ring.isNativeBacked(), "Ring buffer should be backed by native C++ engine");
            assertEquals(16, ring.capacity());
            assertEquals(16L * 8L, ring.memoryBytes(), "Each sample uses 4B float32 + 4B uint32 = 8B");

            // Write 25 samples into capacity-16 ring buffer -> oldest 9 overwritten, newest 16 retained
            for (int i = 0; i < 25; i++) {
                float v = i * 0.25f;
                int c = NativeSignalBridge.voltageToCode(v, 0.0f, 10.0f, 12);
                ring.pushSample(v, c);
            }

            assertEquals(16, ring.size());
            assertEquals(25L, ring.totalWritten());

            float[] vSnap = ring.snapshotVoltages();
            int[] cSnap = ring.snapshotCodes();
            assertEquals(16, vSnap.length);
            assertEquals(16, cSnap.length);

            // Chronological order: sample 9 through sample 24
            assertEquals(9 * 0.25f, vSnap[0], 1e-5f);
            assertEquals(24 * 0.25f, vSnap[15], 1e-5f);

            // Batch push & clear
            ring.clear();
            assertEquals(0, ring.size());
            float[] batchV = {0.5f, 1.5f, 2.5f};
            int[] batchC = NativeSignalBridge.convertVoltagesToCodes(batchV, 0.0f, 5.0f, 8);
            ring.pushBatch(batchV, batchC);
            assertEquals(3, ring.size());
            assertArrayEquals(batchV, ring.snapshotVoltages(), 1e-5f);
            assertArrayEquals(batchC, ring.snapshotCodes());
        }
    }
}
