package ui.editor.signalTab.real;

import ui.editor.signalTab.nativebridge.NativeSignalBridge;

/**
 * Fixed-capacity circular ring buffer storing paired float32 voltage samples
 * and uint32 digital codes (stored as 32-bit int bit-patterns).
 *
 * <p>Uses C++ native RAM storage inside astra_engine.dll when available, with a
 * bounded Java fallback ring buffer so streaming memory never grows unboundedly.
 */
public final class CompactSignalRingBuffer implements AutoCloseable {

    private final int capacity;
    private long nativeHandle;

    // Fallback ring storage used only when native DLL is unavailable
    private final float[] fallbackVoltages;
    private final int[] fallbackCodes;
    private int fallbackHead = 0;
    private int fallbackCount = 0;
    private long fallbackTotalWritten = 0L;
    private final Object fallbackLock = new Object();

    public CompactSignalRingBuffer(int capacity) {
        this.capacity = Math.max(16, capacity);
        long handle = NativeSignalBridge.createRingBuffer(this.capacity);
        if (handle > 0L) {
            this.nativeHandle = handle;
            this.fallbackVoltages = null;
            this.fallbackCodes = null;
        } else {
            this.nativeHandle = 0L;
            this.fallbackVoltages = new float[this.capacity];
            this.fallbackCodes = new int[this.capacity];
        }
    }

    public boolean isNativeBacked() {
        return nativeHandle > 0L;
    }

    public void pushSample(float voltage, int code) {
        if (nativeHandle > 0L) {
            NativeSignalBridge.ringPushSample(nativeHandle, voltage, code);
            return;
        }
        synchronized (fallbackLock) {
            fallbackVoltages[fallbackHead] = voltage;
            fallbackCodes[fallbackHead] = code;
            fallbackHead = (fallbackHead + 1) % capacity;
            if (fallbackCount < capacity) {
                fallbackCount++;
            }
            fallbackTotalWritten++;
        }
    }

    public void pushBatch(float[] voltages, int[] codes) {
        if ((voltages == null && codes == null)) return;
        int count = (voltages != null && codes != null)
                ? Math.min(voltages.length, codes.length)
                : (voltages != null ? voltages.length : codes.length);
        if (count <= 0) return;

        if (nativeHandle > 0L) {
            NativeSignalBridge.ringPushBatch(nativeHandle, voltages, codes);
            return;
        }
        synchronized (fallbackLock) {
            for (int i = 0; i < count; i++) {
                fallbackVoltages[fallbackHead] = (voltages != null) ? voltages[i] : 0.0f;
                fallbackCodes[fallbackHead] = (codes != null) ? codes[i] : 0;
                fallbackHead = (fallbackHead + 1) % capacity;
                if (fallbackCount < capacity) {
                    fallbackCount++;
                }
                fallbackTotalWritten++;
            }
        }
    }

    public float[] snapshotVoltages() {
        return snapshotVoltages(capacity);
    }

    public float[] snapshotVoltages(int maxCount) {
        if (maxCount <= 0) return new float[0];
        if (nativeHandle > 0L) {
            return NativeSignalBridge.ringSnapshotVoltages(nativeHandle, maxCount);
        }
        synchronized (fallbackLock) {
            int toCopy = Math.min(fallbackCount, maxCount);
            float[] out = new float[toCopy];
            int start = (fallbackCount == capacity) ? fallbackHead : 0;
            if (toCopy < fallbackCount) {
                start = (start + (fallbackCount - toCopy)) % capacity;
            }
            for (int i = 0; i < toCopy; i++) {
                out[i] = fallbackVoltages[(start + i) % capacity];
            }
            return out;
        }
    }

    public int[] snapshotCodes() {
        return snapshotCodes(capacity);
    }

    public int[] snapshotCodes(int maxCount) {
        if (maxCount <= 0) return new int[0];
        if (nativeHandle > 0L) {
            return NativeSignalBridge.ringSnapshotCodes(nativeHandle, maxCount);
        }
        synchronized (fallbackLock) {
            int toCopy = Math.min(fallbackCount, maxCount);
            int[] out = new int[toCopy];
            int start = (fallbackCount == capacity) ? fallbackHead : 0;
            if (toCopy < fallbackCount) {
                start = (start + (fallbackCount - toCopy)) % capacity;
            }
            for (int i = 0; i < toCopy; i++) {
                out[i] = fallbackCodes[(start + i) % capacity];
            }
            return out;
        }
    }

    public int size() {
        if (nativeHandle > 0L) {
            return (int) NativeSignalBridge.ringGetInfo(nativeHandle)[0];
        }
        synchronized (fallbackLock) {
            return fallbackCount;
        }
    }

    public int capacity() {
        return capacity;
    }

    public long totalWritten() {
        if (nativeHandle > 0L) {
            return NativeSignalBridge.ringGetInfo(nativeHandle)[2];
        }
        synchronized (fallbackLock) {
            return fallbackTotalWritten;
        }
    }

    public long memoryBytes() {
        if (nativeHandle > 0L) {
            return NativeSignalBridge.ringGetInfo(nativeHandle)[3];
        }
        return (long) capacity * (Float.BYTES + Integer.BYTES);
    }

    public void clear() {
        if (nativeHandle > 0L) {
            NativeSignalBridge.ringClear(nativeHandle);
            return;
        }
        synchronized (fallbackLock) {
            fallbackHead = 0;
            fallbackCount = 0;
            fallbackTotalWritten = 0L;
        }
    }

    @Override
    public void close() {
        if (nativeHandle > 0L) {
            NativeSignalBridge.destroyRingBuffer(nativeHandle);
            nativeHandle = 0L;
        }
    }
}
