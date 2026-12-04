package ui.editor.signalTab.nativebridge;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import java.util.logging.Logger;

import ui.editor.signalTab.generators.NoiseOption;
import ui.editor.signalTab.generators.SignalParameters;
import ui.editor.signalTab.generators.SignalType;
import ui.editor.signalTab.generators.WaveOption;

/**
 * High-performance Java Native Interface (JNI) bridge connecting JavaFX UI
 * to the optimized Astra C++ signal processing backend engine.
 */
public final class NativeSignalBridge {

    private static final Logger LOGGER = Logger.getLogger(NativeSignalBridge.class.getName());
    private static boolean available = false;

    static {
        try {
            // Attempt 1: Load from java.library.path or current working directory
            try {
                System.loadLibrary("astra_engine");
                available = nativeIsAvailable();
            } catch (UnsatisfiedLinkError e1) {
                // Attempt 2: Load directly from working directory file
                File directFile = new File("astra_engine.dll");
                if (directFile.exists()) {
                    System.load(directFile.getAbsolutePath());
                    available = nativeIsAvailable();
                } else {
                    // Attempt 3: Extract from JAR/resources to temporary directory
                    try (InputStream in = NativeSignalBridge.class.getResourceAsStream("/native/win64/astra_engine.dll")) {
                        if (in != null) {
                            Path tempDll = Files.createTempFile("astra_engine_", ".dll");
                            tempDll.toFile().deleteOnExit();
                            Files.copy(in, tempDll, StandardCopyOption.REPLACE_EXISTING);
                            System.load(tempDll.toAbsolutePath().toString());
                            available = nativeIsAvailable();
                        }
                    }
                }
            }
        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "Native Astra C++ Engine DLL could not be loaded. Falling back to Java execution.", t);
            available = false;
        }

        if (available) {
            LOGGER.info("Successfully loaded Astra C++ Native Engine (astra_engine.dll).");
        }
    }

    private NativeSignalBridge() {
    }

    /**
     * Checks if the native C++ engine is loaded and available for computation.
     */
    public static boolean isAvailable() {
        return available;
    }

    /**
     * Generates a waveform buffer in C++.
     */
    public static double[] generateSignal(SignalParameters params) {
        if (params == null) {
            return null;
        }
        SignalType type = params.getSignalType();
        int typeOrdinal = (type != null) ? type.ordinal() : 0;
        return generateSignal(params, typeOrdinal);
    }

    /**
     * Generates a specific waveform type buffer in C++.
     */
    public static double[] generateSignal(SignalParameters params, int typeOrdinal) {
        if (!available || params == null) {
            return null;
        }

        return nativeGenerateSignal(
                typeOrdinal,
                params.getSampleRate(),
                params.getDuration(),
                params.getTotalSamples(),
                params.getAmplitude(),
                params.getFrequency(),
                params.getPhase(),
                params.getOffset(),
                params.getDutyCycle(),
                params.getStepInitial(),
                params.getStepFinal(),
                params.getStepTime(),
                params.getRampStart(),
                params.getRampEnd(),
                params.getRampDuration(),
                params.getPulseStart(),
                params.getPulseWidth(),
                params.getDecayRate(),
                params.getChirpStartFreq(),
                params.getChirpEndFreq(),
                params.getGaussianMean(),
                params.getGaussianStdDev(),
                params.getRandomMin(),
                params.getRandomMax()
        );
    }

    /**
     * Applies wave superposition to sample array in C++.
     */
    public static void applyWaveOption(double[] samples, WaveOption option, double waveAmp, double waveFreq, double sampleRate, double duration) {
        if (!available || samples == null || option == null || option == WaveOption.NONE) {
            return;
        }
        nativeApplyWaveOption(samples, option.ordinal(), waveAmp, waveFreq, sampleRate, duration);
    }

    /**
     * Applies noise synthesis to sample array in C++.
     */
    public static void applyNoiseOption(double[] samples, NoiseOption option, double noiseLevel) {
        if (!available || samples == null || option == null || option == NoiseOption.NONE) {
            return;
        }
        nativeApplyNoiseOption(samples, option.ordinal(), noiseLevel);
    }

    /**
     * Parses and evaluates a mathematical formula expression against sample array in C++.
     */
    public static boolean applyFormula(double[] samples, String formula, double sampleRate, double amplitude, double frequency, double phaseRad, double offset, boolean additive) {
        if (!available || samples == null || formula == null || formula.isBlank()) {
            return false;
        }
        return nativeApplyFormula(samples, formula, sampleRate, amplitude, frequency, phaseRad, offset, additive);
    }

    /**
     * Validates a mathematical expression formula in C++.
     */
    public static String validateFormula(String formula) {
        if (!available || formula == null) {
            return null;
        }
        return nativeValidateFormula(formula);
    }

    /**
     * Computes signal statistics in C++.
     * Returns an array of: [min, max, mean, rms, stdDev, peakToPeak, sampleCount, durationSec, sampleRate, peak, crestFactor]
     */
    public static double[] calculateStatistics(double[] samples, double sampleRate) {
        if (!available || samples == null || samples.length == 0) {
            return null;
        }
        return nativeCalculateStatistics(samples, sampleRate);
    }

    // =========================================================================
    // Native HDF5 C++ Methods
    // =========================================================================

    public static boolean openHdf5File(String filePath) {
        if (!available || filePath == null || filePath.isBlank()) {
            return false;
        }
        try {
            return nativeOpenHdf5File(filePath);
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean registerHdf5Stream(String path, String name, String type, String device, String unit, double sampleRate) {
        if (!available || path == null) {
            return false;
        }
        try {
            return nativeRegisterHdf5Stream(path, name != null ? name : "", type != null ? type : "", device != null ? device : "", unit != null ? unit : "", sampleRate);
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean appendHdf5Chunk(String path, double[] samples) {
        if (!available || path == null || samples == null || samples.length == 0) {
            return false;
        }
        try {
            return nativeAppendHdf5Chunk(path, samples);
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static void closeHdf5File() {
        if (!available) return;
        try {
            nativeCloseHdf5File();
        } catch (UnsatisfiedLinkError ignored) {
        }
    }

    // =========================================================================
    // Native JNI Declarations
    // =========================================================================

    private static native boolean nativeIsAvailable();

    private static native boolean nativeOpenHdf5File(String filePath);

    private static native boolean nativeRegisterHdf5Stream(String path, String name, String type, String device, String unit, double sampleRate);

    private static native boolean nativeAppendHdf5Chunk(String path, double[] samples);

    private static native void nativeCloseHdf5File();

    private static native double[] nativeGenerateSignal(
            int signalType,
            double sampleRate,
            double duration,
            int totalSamples,
            double amplitude,
            double frequency,
            double phase,
            double offset,
            double dutyCycle,
            double stepInitial,
            double stepFinal,
            double stepTime,
            double rampStart,
            double rampEnd,
            double rampDuration,
            double pulseStart,
            double pulseWidth,
            double decayRate,
            double chirpStartFreq,
            double chirpEndFreq,
            double gaussianMean,
            double gaussianStdDev,
            double randomMin,
            double randomMax
    );

    private static native void nativeApplyWaveOption(
            double[] samples,
            int waveOption,
            double waveAmp,
            double waveFreq,
            double sampleRate,
            double duration
    );

    private static native void nativeApplyNoiseOption(
            double[] samples,
            int noiseOption,
            double noiseLevel
    );

    private static native boolean nativeApplyFormula(
            double[] samples,
            String formula,
            double sampleRate,
            double amplitude,
            double frequency,
            double phaseRad,
            double offset,
            boolean additive
    );

    private static native String nativeValidateFormula(String formula);

    private static native double[] nativeCalculateStatistics(
            double[] samples,
            double sampleRate
    );

    // =========================================================================
    // SimSensor Thermal Model Methods
    // =========================================================================

    public static double stepSimSensor(double currentTemp, double ambientTemp, double heatWatts, double rth, double cth, double dt, boolean fanActive, boolean throttled) {
        // Active cooling fan forced-convection thermal dissipation model:
        // 1. Passive throttling cuts effective heat generation to 70% under throttling trip
        double effHeat = throttled ? (heatWatts * 0.70) : heatWatts;
        // 2. Active cooling fan provides forced convection, dropping thermal resistance by 80% (0.20 * rth)
        double effRth = fanActive ? (rth * 0.20) : rth;
        // 3. Forced airflow convective heat removal (15.0W when fan is active)
        double fanAirflowWatts = fanActive ? 15.0 : 0.0;
        double dissipation = ((currentTemp - ambientTemp) / (effRth > 0.001 ? effRth : 0.001)) + fanAirflowWatts;
        double net = effHeat - dissipation;
        double delta = (net / (cth > 0.001 ? cth : 1.0)) * dt;
        return currentTemp + delta;
    }

    private static native double nativeSimSensorStep(
            double currentTemp,
            double ambientTemp,
            double heatWatts,
            double rth,
            double cth,
            double dt,
            boolean fanActive,
            boolean throttled
    );

    // =========================================================================
    // Phase 1: A2D (ADC) / D2A (DAC) & Compact float32 / uint32 Ring Buffer
    // =========================================================================

    public static int clampBitDepth(int bitDepth) {
        return Math.max(1, Math.min(32, bitDepth));
    }

    public static long maxDigitalCode(int bitDepth) {
        int bits = clampBitDepth(bitDepth);
        return (bits == 32) ? 0xFFFFFFFFL : ((1L << bits) - 1L);
    }

    /**
     * Converts an analog voltage (float32) to a clamped uint32 digital quantization code
     * returned as a raw 32-bit int bit-pattern (use {@link Integer#toUnsignedLong(int)} for 32-bit unsigned value).
     */
    public static int voltageToCode(float voltage, float vMin, float vMax, int bitDepth) {
        if (available) {
            try {
                return nativeVoltageToCode(voltage, vMin, vMax, bitDepth);
            } catch (UnsatisfiedLinkError ignored) {}
        }
        double span = (double) vMax - (double) vMin;
        if (span <= 0.0 || Float.isNaN(voltage) || Float.isNaN(vMin) || Float.isNaN(vMax)) {
            return 0;
        }
        double norm = ((double) voltage - (double) vMin) / span;
        if (norm <= 0.0) return 0;
        long maxCode = maxDigitalCode(bitDepth);
        if (norm >= 1.0) return (int) maxCode;
        long rounded = Math.round(norm * (double) maxCode);
        if (rounded <= 0L) return 0;
        if (rounded > maxCode) rounded = maxCode;
        return (int) rounded;
    }

    /**
     * Convenience wrapper returning the quantized digital code as an unsigned long [0, 2^N - 1].
     */
    public static long voltageToCodeUnsigned(float voltage, float vMin, float vMax, int bitDepth) {
        return Integer.toUnsignedLong(voltageToCode(voltage, vMin, vMax, bitDepth));
    }

    /**
     * Reconstructs an analog float32 voltage from a raw uint32 code bit-pattern.
     */
    public static float codeToVoltage(int code, float vMin, float vMax, int bitDepth) {
        if (available) {
            try {
                return nativeCodeToVoltage(code, vMin, vMax, bitDepth);
            } catch (UnsatisfiedLinkError ignored) {}
        }
        double span = (double) vMax - (double) vMin;
        if (span <= 0.0 || Float.isNaN(vMin) || Float.isNaN(vMax)) {
            return vMin;
        }
        long maxCode = maxDigitalCode(bitDepth);
        if (maxCode == 0L) return vMin;
        long uCode = Math.min(Integer.toUnsignedLong(code), maxCode);
        double ratio = (double) uCode / (double) maxCode;
        return (float) ((double) vMin + ratio * span);
    }

    /**
     * Convenience wrapper accepting an unsigned long digital code [0, 2^N - 1].
     */
    public static float codeToVoltage(long unsignedCode, float vMin, float vMax, int bitDepth) {
        long clamped = Math.max(0L, Math.min(maxDigitalCode(bitDepth), unsignedCode));
        return codeToVoltage((int) clamped, vMin, vMax, bitDepth);
    }

    /**
     * Batch A2D conversion: float32 voltages -> uint32 raw code array (stored as int[]).
     */
    public static int[] convertVoltagesToCodes(float[] voltages, float vMin, float vMax, int bitDepth) {
        if (voltages == null || voltages.length == 0) {
            return new int[0];
        }
        if (available) {
            try {
                return nativeConvertVoltagesToCodes(voltages, vMin, vMax, bitDepth);
            } catch (UnsatisfiedLinkError ignored) {}
        }
        int[] out = new int[voltages.length];
        for (int i = 0; i < voltages.length; i++) {
            out[i] = voltageToCode(voltages[i], vMin, vMax, bitDepth);
        }
        return out;
    }

    /**
     * Batch D2A reconstruction: uint32 raw codes -> float32 voltages.
     */
    public static float[] convertCodesToVoltages(int[] codes, float vMin, float vMax, int bitDepth) {
        if (codes == null || codes.length == 0) {
            return new float[0];
        }
        if (available) {
            try {
                return nativeConvertCodesToVoltages(codes, vMin, vMax, bitDepth);
            } catch (UnsatisfiedLinkError ignored) {}
        }
        float[] out = new float[codes.length];
        for (int i = 0; i < codes.length; i++) {
            out[i] = codeToVoltage(codes[i], vMin, vMax, bitDepth);
        }
        return out;
    }

    /**
     * Quantizes float32 voltages through ADC -> DAC reconstruction.
     */
    public static float[] quantizeVoltages(float[] voltages, float vMin, float vMax, int bitDepth) {
        if (voltages == null || voltages.length == 0) {
            return new float[0];
        }
        if (available) {
            try {
                return nativeQuantizeVoltages(voltages, vMin, vMax, bitDepth);
            } catch (UnsatisfiedLinkError ignored) {}
        }
        float[] out = new float[voltages.length];
        for (int i = 0; i < voltages.length; i++) {
            int code = voltageToCode(voltages[i], vMin, vMax, bitDepth);
            out[i] = codeToVoltage(code, vMin, vMax, bitDepth);
        }
        return out;
    }

    public static long createRingBuffer(int capacity) {
        if (!available) return 0L;
        try {
            return nativeCreateRingBuffer(capacity);
        } catch (UnsatisfiedLinkError e) {
            return 0L;
        }
    }

    public static void destroyRingBuffer(long handle) {
        if (!available || handle <= 0L) return;
        try {
            nativeDestroyRingBuffer(handle);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    public static void ringPushSample(long handle, float voltage, int code) {
        if (!available || handle <= 0L) return;
        try {
            nativeRingPushSample(handle, voltage, code);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    public static void ringPushBatch(long handle, float[] voltages, int[] codes) {
        if (!available || handle <= 0L) return;
        try {
            nativeRingPushBatch(handle, voltages, codes);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    public static float[] ringSnapshotVoltages(long handle, int maxCount) {
        if (!available || handle <= 0L || maxCount <= 0) return new float[0];
        try {
            return nativeRingSnapshotVoltages(handle, maxCount);
        } catch (UnsatisfiedLinkError e) {
            return new float[0];
        }
    }

    public static int[] ringSnapshotCodes(long handle, int maxCount) {
        if (!available || handle <= 0L || maxCount <= 0) return new int[0];
        try {
            return nativeRingSnapshotCodes(handle, maxCount);
        } catch (UnsatisfiedLinkError e) {
            return new int[0];
        }
    }

    /**
     * Returns [size, capacity, totalWritten, memoryBytes].
     */
    public static long[] ringGetInfo(long handle) {
        if (!available || handle <= 0L) return new long[]{0L, 0L, 0L, 0L};
        try {
            return nativeRingGetInfo(handle);
        } catch (UnsatisfiedLinkError e) {
            return new long[]{0L, 0L, 0L, 0L};
        }
    }

    public static void ringClear(long handle) {
        if (!available || handle <= 0L) return;
        try {
            nativeRingClear(handle);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    private static native int nativeVoltageToCode(float voltage, float vMin, float vMax, int bitDepth);
    private static native float nativeCodeToVoltage(int code, float vMin, float vMax, int bitDepth);
    private static native int[] nativeConvertVoltagesToCodes(float[] voltages, float vMin, float vMax, int bitDepth);
    private static native float[] nativeConvertCodesToVoltages(int[] codes, float vMin, float vMax, int bitDepth);
    private static native float[] nativeQuantizeVoltages(float[] voltages, float vMin, float vMax, int bitDepth);

    private static native long nativeCreateRingBuffer(int capacity);
    private static native void nativeDestroyRingBuffer(long handle);
    private static native void nativeRingPushSample(long handle, float voltage, int code);
    private static native void nativeRingPushBatch(long handle, float[] voltages, int[] codes);
    private static native float[] nativeRingSnapshotVoltages(long handle, int maxCount);
    private static native int[] nativeRingSnapshotCodes(long handle, int maxCount);
    private static native long[] nativeRingGetInfo(long handle);
    private static native void nativeRingClear(long handle);
}
