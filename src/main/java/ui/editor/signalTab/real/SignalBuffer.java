package ui.editor.signalTab.real;

import java.util.Arrays;

/**
 * High-performance, thread-safe primitive double buffer for continuous sensor sample acquisition.
 * Supports efficient background append operations, full data snapshot extraction,
 * and rolling window extraction for real-time JavaFX visualization.
 */
public final class SignalBuffer {

    private static final int DEFAULT_INITIAL_CAPACITY = 16384;
    private static final double GROWTH_FACTOR = 1.5;

    private double[] buffer;
    private int size;
    private final Object lock = new Object();

    public SignalBuffer() {
        this(DEFAULT_INITIAL_CAPACITY);
    }

    public SignalBuffer(int initialCapacity) {
        int cap = Math.max(128, initialCapacity);
        this.buffer = new double[cap];
        this.size = 0;
    }

    /**
     * Appends a single sample to the buffer.
     */
    public void append(double value) {
        synchronized (lock) {
            ensureCapacity(size + 1);
            buffer[size++] = value;
        }
    }

    /**
     * Appends multiple samples to the buffer.
     */
    public void append(double[] values, int length) {
        if (values == null || length <= 0) return;
        synchronized (lock) {
            int toCopy = Math.min(values.length, length);
            ensureCapacity(size + toCopy);
            System.arraycopy(values, 0, buffer, size, toCopy);
            size += toCopy;
        }
    }

    /**
     * Number of acquired samples in the buffer.
     */
    public int size() {
        synchronized (lock) {
            return size;
        }
    }

    /**
     * Resets the buffer head to zero, clearing all samples.
     */
    public void clear() {
        synchronized (lock) {
            size = 0;
        }
    }

    /**
     * Returns a sample at the specified zero-based index.
     */
    public double get(int index) {
        synchronized (lock) {
            if (index < 0 || index >= size) {
                throw new IndexOutOfBoundsException("Index " + index + " out of bounds for size " + size);
            }
            return buffer[index];
        }
    }

    /**
     * Returns an independent copy of all accumulated samples.
     */
    public double[] toArray() {
        synchronized (lock) {
            return Arrays.copyOf(buffer, size);
        }
    }

    /**
     * Retrieves the most recent N samples from the buffer.
     * Useful for rolling chart updates without allocating millions of points.
     *
     * @param maxCount maximum number of trailing samples to return
     * @return trailing samples array
     */
    public double[] getRecentSamples(int maxCount) {
        synchronized (lock) {
            if (size == 0) {
                return new double[0];
            }
            int count = Math.min(size, maxCount);
            int start = size - count;
            double[] result = new double[count];
            System.arraycopy(buffer, start, result, 0, count);
            return result;
        }
    }

    /**
     * Returns the start sample offset of the current rolling window.
     */
    public int getRecentStartOffset(int maxCount) {
        synchronized (lock) {
            return Math.max(0, size - maxCount);
        }
    }

    private void ensureCapacity(int minCapacity) {
        if (minCapacity > buffer.length) {
            int newCapacity = (int) (buffer.length * GROWTH_FACTOR);
            if (newCapacity < minCapacity) {
                newCapacity = minCapacity;
            }
            buffer = Arrays.copyOf(buffer, newCapacity);
        }
    }
}
