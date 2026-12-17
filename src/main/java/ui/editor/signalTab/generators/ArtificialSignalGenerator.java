package ui.editor.signalTab.generators;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.nativebridge.NativeSignalBridge;
import ui.editor.signalTab.real.CompactSignalRingBuffer;

/**
 * Coordinator and factory for artificial signal generation.
 * Dispatches to the appropriate generator implementation based on {@link SignalType}.
 */
public final class ArtificialSignalGenerator {

    private static final Map<SignalType, SignalGenerator> GENERATORS = new EnumMap<>(SignalType.class);

    static {
        GENERATORS.put(SignalType.STEP, new StepSignalGenerator());
        GENERATORS.put(SignalType.RAMP, new RampSignalGenerator());
        GENERATORS.put(SignalType.CONSTANT, new ConstantSignalGenerator());
        GENERATORS.put(SignalType.PULSE, new PulseSignalGenerator());
        GENERATORS.put(SignalType.EXPONENTIAL, new ExponentialSignalGenerator());
        GENERATORS.put(SignalType.SINE, new SineWaveGenerator());
        GENERATORS.put(SignalType.SQUARE, new SquareWaveGenerator());
        GENERATORS.put(SignalType.CHIRP, new ChirpSignalGenerator());
    }

    private ArtificialSignalGenerator() {
    }

    /**
     * Complete result of a signal generation run.
     */
    public record GeneratedSignalResult(
            double[] samples,
            SignalParameters parameters,
            double min,
            double max,
            double peak,
            double mean,
            double rms,
            double crestFactor
    ) {
        /**
         * Converts this result into an immutable {@link Signal} ready to publish into {@link SignalRegistry}.
         */
        public Signal toSignal() {
            Double amp = null;
            Double freq = null;
            SignalType type = parameters.getSignalType();
            if (parameters.isWaveActive()) {
                amp = parameters.getWaveAmplitude();
                freq = parameters.getWaveFrequency();
            } else if (type == SignalType.SINE || type == SignalType.SQUARE) {
                amp = parameters.getAmplitude();
                freq = parameters.getFrequency();
            } else if (type == SignalType.CHIRP) {
                amp = parameters.getAmplitude();
                freq = parameters.getChirpStartFreq();
            } else if (type == SignalType.PULSE || type == SignalType.EXPONENTIAL) {
                amp = parameters.getAmplitude();
            }

            return new Signal(
                    SignalRegistry.nextId(),
                    parameters.getSignalName(),
                    type.getDisplayName(),
                    "ARTIFICIAL",
                    parameters.getSampleRate(),
                    samples,
                    parameters.getUnit(),
                    false,
                    amp,
                    freq,
                    null
            );
        }
    }

    /**
     * Generates a waveform according to the provided parameters.
     *
     * @param params parameters for generation
     * @return GeneratedSignalResult containing samples and computed metrics
     * @throws Exception if generation fails or validation errors occur
     */
    public static GeneratedSignalResult generate(SignalParameters params) throws Exception {
        if (params == null) {
            throw new IllegalArgumentException("SignalParameters cannot be null.");
        }

        List<String> errors = params.validate();
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", errors));
        }

        double[] samples = null;
        if (params.getCsvOption() == CsvOption.REPLACE && params.getCsvFile() != null) {
            SignalCsvUtil.CsvSignalData csvData = SignalCsvUtil.readFromCsv(params.getCsvFile(), params.getSampleRate());
            samples = csvData.samples();
        } else if (params.getCustomOption() == CustomOption.REPLACE && !params.getFormula().isBlank()) {
            int totalSamples = params.getTotalSamples();
            samples = new double[totalSamples];
            double rate = params.getSampleRate() > 0 ? params.getSampleRate() : 100.0;
            double A = params.getAmplitude();
            double f = params.getFrequency();
            double phaseRad = Math.toRadians(params.getPhase());
            double off = params.getOffset();

            boolean handled = false;
            if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
                handled = ui.editor.signalTab.nativebridge.NativeSignalBridge.applyFormula(samples, params.getFormula(), rate, A, f, phaseRad, off, false);
            }
            if (!handled) {
                FormulaParser.CompiledFormula compiled = FormulaParser.parse(params.getFormula());
                for (int i = 0; i < totalSamples; i++) {
                    double t = i / rate;
                    samples[i] = compiled.evaluate(t, A, f, phaseRad, off);
                }
            }
        } else {
            SignalType type = params.getSignalType();
            if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable() && type != null) {
                samples = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params);
            }
            if (samples == null) {
                SignalGenerator generator = GENERATORS.get(type);
                if (generator == null) {
                    throw new UnsupportedOperationException("No generator registered for signal type: " + type);
                }
                samples = generator.generate(params);
            }
        }

        if (samples == null || samples.length == 0) {
            throw new IllegalStateException("Generator produced an empty sample array.");
        }

        // Apply Wave Option if selected
        WaveOption waveOpt = params.getWaveOption();
        if (waveOpt != null && waveOpt != WaveOption.NONE && params.getWaveAmplitude() > 0) {
            double waveAmp = params.getWaveAmplitude();
            double waveFreq = params.getWaveFrequency();
            double rate = params.getSampleRate() > 0 ? params.getSampleRate() : 100.0;
            double dur = params.getDuration() > 0 ? params.getDuration() : 10.0;

            if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
                ui.editor.signalTab.nativebridge.NativeSignalBridge.applyWaveOption(samples, waveOpt, waveAmp, waveFreq, rate, dur);
            } else {
                for (int i = 0; i < samples.length; i++) {
                    double t = i / rate;
                    double waveVal = switch (waveOpt) {
                        case SINE -> waveAmp * Math.sin(2 * Math.PI * waveFreq * t);
                        case COSINE -> waveAmp * Math.cos(2 * Math.PI * waveFreq * t);
                        case SQUARE -> waveAmp * (Math.sin(2 * Math.PI * waveFreq * t) >= 0 ? 1.0 : -1.0);
                        case TRIANGLE -> waveAmp * (2.0 / Math.PI * Math.asin(Math.sin(2 * Math.PI * waveFreq * t)));
                        case SAWTOOTH -> {
                            double phaseFrac = (waveFreq * t) - Math.floor(waveFreq * t);
                            yield waveAmp * (2.0 * phaseFrac - 1.0);
                        }
                        case CHIRP -> {
                            double sweep = (waveFreq * 4.0 - waveFreq) / Math.max(0.1, dur);
                            yield waveAmp * Math.sin(2 * Math.PI * (waveFreq * t + 0.5 * sweep * t * t));
                        }
                        default -> 0.0;
                    };
                    samples[i] += waveVal;
                }
            }
        }

        // Apply Custom Formula Additive Superposition if selected
        if (params.getCustomOption() == CustomOption.ADDITIVE && !params.getFormula().isBlank()) {
            double rate = params.getSampleRate() > 0 ? params.getSampleRate() : 100.0;
            double A = params.getAmplitude();
            double f = params.getFrequency();
            double phaseRad = Math.toRadians(params.getPhase());
            double off = params.getOffset();

            boolean handled = false;
            if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
                handled = ui.editor.signalTab.nativebridge.NativeSignalBridge.applyFormula(samples, params.getFormula(), rate, A, f, phaseRad, off, true);
            }
            if (!handled) {
                FormulaParser.CompiledFormula compiled = FormulaParser.parse(params.getFormula());
                for (int i = 0; i < samples.length; i++) {
                    double t = i / rate;
                    samples[i] += compiled.evaluate(t, A, f, phaseRad, off);
                }
            }
        }

        // Apply CSV Additive Superposition if selected
        if (params.getCsvOption() == CsvOption.ADDITIVE && params.getCsvFile() != null) {
            SignalCsvUtil.CsvSignalData csvData = SignalCsvUtil.readFromCsv(params.getCsvFile(), params.getSampleRate());
            double[] csvSamples = csvData.samples();
            if (csvSamples != null && csvSamples.length > 0) {
                for (int i = 0; i < samples.length; i++) {
                    samples[i] += csvSamples[i % csvSamples.length];
                }
            }
        }

        // Apply Noise Option if selected
        NoiseOption noiseOpt = params.getNoiseOption();
        if (noiseOpt != null && noiseOpt != NoiseOption.NONE && params.getNoiseLevel() > 0) {
            if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
                ui.editor.signalTab.nativebridge.NativeSignalBridge.applyNoiseOption(samples, noiseOpt, params.getNoiseLevel());
            } else {
                java.util.Random rand = new java.util.Random();
                double level = params.getNoiseLevel();
                double drift = 0.0;
                for (int i = 0; i < samples.length; i++) {
                    double noiseVal = switch (noiseOpt) {
                        case GAUSSIAN -> rand.nextGaussian() * level;
                        case UNIFORM -> (rand.nextDouble() * 2.0 - 1.0) * level;
                        case SENSOR_DRIFT -> {
                            drift = 0.85 * drift + rand.nextGaussian() * (level * 0.5);
                            yield drift + rand.nextGaussian() * (level * 0.5);
                        }
                        case HIGH_FREQUENCY -> ((i % 2 == 0 ? 1.0 : -1.0) * (0.5 + 0.5 * rand.nextDouble())) * level;
                        default -> 0.0;
                    };
                    samples[i] += noiseVal;
                }
            }
        }

        // Apply A2D Quantization Stage if enabled (float32 voltages <-> uint32 digital codes via C++ AdcDacEngine)
        if (params.isA2dEnabled()) {
            float[] analogFloat = new float[samples.length];
            if (params.isA2dUseSliderValue()) {
                float sliderV = params.getA2dSliderVoltage();
                java.util.Arrays.fill(analogFloat, sliderV);
            } else {
                for (int i = 0; i < samples.length; i++) {
                    analogFloat[i] = (float) samples[i];
                }
            }
            int bits = params.getA2dBitDepth();
            float vMin = params.getA2dVMin();
            float vMax = params.getA2dVMax();

            int[] codes = NativeSignalBridge.convertVoltagesToCodes(analogFloat, vMin, vMax, bits);
            float[] quantized = NativeSignalBridge.convertCodesToVoltages(codes, vMin, vMax, bits);

            // Stage compact float32 + uint32 stream into C++ ring buffer
            try (CompactSignalRingBuffer ring = new CompactSignalRingBuffer(samples.length)) {
                ring.pushBatch(quantized, codes);
            }

            if (params.isA2dOutputDigitalCodes()) {
                for (int i = 0; i < samples.length; i++) {
                    samples[i] = (double) Integer.toUnsignedLong(codes[i]);
                }
            } else {
                for (int i = 0; i < samples.length; i++) {
                    samples[i] = quantized[i];
                }
            }
        }

        // Calculate statistics
        double min;
        double max;
        double peak;
        double mean;
        double rms;
        double crestFactor;

        double[] stats = ui.editor.signalTab.nativebridge.NativeSignalBridge.calculateStatistics(samples, params.getSampleRate());
        if (stats != null && stats.length >= 11) {
            min = stats[0];
            max = stats[1];
            mean = stats[2];
            rms = stats[3];
            peak = stats[9];
            crestFactor = stats[10];
        } else {
            min = Double.POSITIVE_INFINITY;
            max = Double.NEGATIVE_INFINITY;
            peak = 0.0;
            double sum = 0.0;
            double sumSq = 0.0;

            for (double s : samples) {
                if (s < min) min = s;
                if (s > max) max = s;
                double abs = Math.abs(s);
                if (abs > peak) peak = abs;
                sum += s;
                sumSq += s * s;
            }

            int n = samples.length;
            mean = sum / n;
            rms = Math.sqrt(sumSq / n);
            crestFactor = (rms > 0.0001) ? peak / rms : 1.0;
        }

        return new GeneratedSignalResult(samples, params, min, max, peak, mean, rms, crestFactor);
    }
}
