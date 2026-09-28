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
    // Native JNI Declarations
    // =========================================================================

    private static native boolean nativeIsAvailable();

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
}
