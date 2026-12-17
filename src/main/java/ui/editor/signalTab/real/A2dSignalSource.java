package ui.editor.signalTab.real;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import ui.editor.signalTab.nativebridge.NativeSignalBridge;

/**
 * Real-time A2D (Analog-to-Digital Converter) signal source backed by the
 * Phase 1 C++ AdcDacEngine and CompactSignalRingBuffer (float32 + uint32).
 *
 * <p>Supports configurable bit depth (8, 12, 16, 24, 32-bit), reference voltage
 * bounds [vMin, vMax], manual interactive voltage/digital slider input or
 * swept analog test excitation, and live quantization telemetry.
 */
public class A2dSignalSource implements RealSignalSource {

    public enum InputDriveMode {
        MANUAL_SLIDER("Manual Voltage / Digital Slider"),
        ANALOG_SINE_TEST("Simulated Analog Sine Excitation");

        private final String displayName;

        InputDriveMode(String displayName) {
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private volatile int bitDepth;
    private volatile float vMin;
    private volatile float vMax;
    private volatile float targetVoltage;
    private volatile boolean outputDigitalCodes;
    private volatile InputDriveMode driveMode = InputDriveMode.MANUAL_SLIDER;
    private volatile double sineFrequencyHz = 1.0;

    private final double sampleRate;
    private final double durationSec;
    private final CompactSignalRingBuffer ringBuffer;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private Thread workerThread;

    private volatile float lastQuantizedVoltage;
    private volatile long lastDigitalCode;

    public A2dSignalSource() {
        this(8, 0.0f, 5.0f, 2.5f, 50.0, 0.0, false);
    }

    public A2dSignalSource(int bitDepth,
                           float vMin,
                           float vMax,
                           float initialVoltage,
                           double sampleRate,
                           double durationSec,
                           boolean outputDigitalCodes) {
        this(bitDepth, vMin, vMax, initialVoltage, sampleRate, durationSec, outputDigitalCodes, 16384);
    }

    public A2dSignalSource(int bitDepth,
                           float vMin,
                           float vMax,
                           float initialVoltage,
                           double sampleRate,
                           double durationSec,
                           boolean outputDigitalCodes,
                           int ringCapacity) {
        this.bitDepth = NativeSignalBridge.clampBitDepth(bitDepth);
        this.vMin = vMin;
        this.vMax = (vMax > vMin) ? vMax : (vMin + 5.0f);
        this.targetVoltage = clampVoltage(initialVoltage, this.vMin, this.vMax);
        this.sampleRate = sampleRate > 0 ? sampleRate : 50.0;
        this.durationSec = durationSec;
        this.outputDigitalCodes = outputDigitalCodes;
        this.ringBuffer = new CompactSignalRingBuffer(ringCapacity);
        recomputeCurrentState();
    }

    private static float clampVoltage(float v, float min, float max) {
        if (Float.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }

    private void recomputeCurrentState() {
        int rawCode = NativeSignalBridge.voltageToCode(targetVoltage, vMin, vMax, bitDepth);
        this.lastDigitalCode = Integer.toUnsignedLong(rawCode);
        this.lastQuantizedVoltage = NativeSignalBridge.codeToVoltage(rawCode, vMin, vMax, bitDepth);
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.A2D_CONVERTER;
    }

    @Override
    public String getName() {
        return "A2D Converter (" + bitDepth + "-bit)";
    }

    @Override
    public String getDeviceName() {
        return String.format(Locale.ROOT, "Astra A2D %d-bit [%.2fV..%.2fV]", bitDepth, vMin, vMax);
    }

    @Override
    public double getSampleRate() {
        return sampleRate;
    }

    @Override
    public String getUnit() {
        return outputDigitalCodes ? "counts" : "V";
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SourceAvailability.available(
                "Astra A2D (ADC) Driver Ready (" + bitDepth + "-bit, C++ Engine: "
                        + (NativeSignalBridge.isAvailable() ? "Native" : "Java Fallback") + ")",
                List.of("Astra A2D Hardware / Mock Channel")
        );
    }

    @Override
    public synchronized void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);
        ringBuffer.clear();

        if (statusListener != null) {
            statusListener.onStatus("Starting " + getName() + " at " + sampleRate + " Hz (" + getUnit() + ")...");
        }

        workerThread = new Thread(() -> runLoop(sampleListener, statusListener), "A2D-Converter-Worker");
        workerThread.setDaemon(true);
        workerThread.start();
    }

    private void runLoop(SampleListener sampleListener, StatusListener statusListener) {
        long intervalMs = Math.max(2L, Math.round(1000.0 / sampleRate));
        long sampleCount = 0;
        long maxSamples = (durationSec > 0) ? (long) Math.ceil(sampleRate * durationSec) : Long.MAX_VALUE;

        try {
            while (running.get() && sampleCount < maxSamples) {
                if (paused.get()) {
                    Thread.sleep(20);
                    continue;
                }

                double elapsedSec = sampleCount / sampleRate;
                float analogIn = computeInputVoltage(elapsedSec);

                int rawCode = NativeSignalBridge.voltageToCode(analogIn, vMin, vMax, bitDepth);
                long unsignedCode = Integer.toUnsignedLong(rawCode);
                float quantizedV = NativeSignalBridge.codeToVoltage(rawCode, vMin, vMax, bitDepth);

                this.lastDigitalCode = unsignedCode;
                this.lastQuantizedVoltage = quantizedV;

                ringBuffer.pushSample(quantizedV, rawCode);

                double emitted = outputDigitalCodes ? (double) unsignedCode : (double) quantizedV;
                if (sampleListener != null) {
                    sampleListener.onSample(elapsedSec, emitted);
                }

                if (statusListener != null) {
                    double span = Math.max(1e-6, (double) vMax - (double) vMin);
                    double norm = Math.max(0.0, Math.min(1.0, ((double) quantizedV - (double) vMin) / span));
                    statusListener.onLevel(norm);

                    if (sampleCount % (long) Math.max(1.0, sampleRate / 4.0) == 0) {
                        statusListener.onStatus(buildStatusString(analogIn, quantizedV, unsignedCode));
                    }
                }

                sampleCount++;
                try {
                    Thread.sleep(intervalMs);
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            if (statusListener != null && durationSec > 0) {
                statusListener.onStatus("A2D acquisition completed (" + sampleCount + " samples).");
            }
        } catch (Throwable ex) {
            if (statusListener != null) {
                statusListener.onError("A2D source error: " + ex.getMessage());
            }
        } finally {
            running.set(false);
            if (statusListener != null) {
                statusListener.onComplete();
            }
        }
    }

    private float computeInputVoltage(double tSec) {
        if (driveMode == InputDriveMode.ANALOG_SINE_TEST) {
            float mid = (vMin + vMax) * 0.5f;
            float amp = (vMax - vMin) * 0.5f;
            return (float) (mid + amp * Math.sin(2.0 * Math.PI * sineFrequencyHz * tSec));
        }
        return targetVoltage;
    }

    private String buildStatusString(float analogIn, float quantizedV, long code) {
        return String.format(
                Locale.ROOT,
                "A2D [%d-bit] | Vin: %.3f V -> Code: %d (0x%X) -> Q: %.3f V | Ring: %d/%d",
                bitDepth, analogIn, code, code, quantizedV, ringBuffer.size(), ringBuffer.capacity()
        );
    }

    @Override
    public void pause() {
        paused.set(true);
    }

    @Override
    public void resume() {
        paused.set(false);
    }

    @Override
    public synchronized void stop() {
        if (!running.getAndSet(false)) {
            return;
        }
        paused.set(false);
        if (workerThread != null) {
            workerThread.interrupt();
            try {
                workerThread.join(800);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            workerThread = null;
        }
    }

    @Override
    public synchronized void close() {
        stop();
        ringBuffer.close();
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isPaused() {
        return paused.get();
    }

    // Live bidirectional setters & telemetry getters
    public void setTargetVoltage(float voltage) {
        this.targetVoltage = clampVoltage(voltage, vMin, vMax);
        recomputeCurrentState();
    }

    public void setTargetDigitalCode(long code) {
        long clamped = Math.max(0L, Math.min(NativeSignalBridge.maxDigitalCode(bitDepth), code));
        this.targetVoltage = NativeSignalBridge.codeToVoltage(clamped, vMin, vMax, bitDepth);
        recomputeCurrentState();
    }

    public void setVoltageRange(float minV, float maxV) {
        if (maxV > minV) {
            this.vMin = minV;
            this.vMax = maxV;
            this.targetVoltage = clampVoltage(this.targetVoltage, minV, maxV);
            recomputeCurrentState();
        }
    }

    public void setBitDepth(int bitDepth) {
        this.bitDepth = NativeSignalBridge.clampBitDepth(bitDepth);
        recomputeCurrentState();
    }

    public void setOutputDigitalCodes(boolean outputDigitalCodes) {
        this.outputDigitalCodes = outputDigitalCodes;
    }

    public void setDriveMode(InputDriveMode driveMode) {
        if (driveMode != null) {
            this.driveMode = driveMode;
        }
    }

    public void setSineFrequencyHz(double hz) {
        if (hz > 0) {
            this.sineFrequencyHz = hz;
        }
    }

    public int getBitDepth() {
        return bitDepth;
    }

    public float getVMin() {
        return vMin;
    }

    public float getVMax() {
        return vMax;
    }

    public float getTargetVoltage() {
        return targetVoltage;
    }

    public float getLastQuantizedVoltage() {
        return lastQuantizedVoltage;
    }

    public long getLastDigitalCode() {
        return lastDigitalCode;
    }

    public boolean isOutputDigitalCodes() {
        return outputDigitalCodes;
    }

    public InputDriveMode getDriveMode() {
        return driveMode;
    }

    public CompactSignalRingBuffer getRingBuffer() {
        return ringBuffer;
    }
}
