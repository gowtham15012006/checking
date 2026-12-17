package ui.editor.signalTab.generators;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Parameter container for configuring any of the supported artificial signal types.
 */
public class SignalParameters {

    private SignalType signalType = SignalType.STEP;
    private String signalName = "Test_Step";
    private double sampleRate = 100.0;
    private double duration = 10.0;
    private String unit = "V";

    // Periodic & General Waveform Parameters
    private double amplitude = 1.0;
    private double frequency = 1.0;
    private double phase = 0.0; // degrees
    private double offset = 0.0;
    private double dutyCycle = 0.5; // for square wave (0.0 to 1.0)

    // Step Signal
    private double stepInitial = 0.0;
    private double stepFinal = 1.0;
    private double stepTime = 1.0; // seconds

    // Ramp Signal
    private double rampStart = 0.0;
    private double rampEnd = 1.0;
    private double rampDuration = 5.0; // seconds

    // Pulse Signal
    private double pulseStart = 1.0;
    private double pulseWidth = 2.0;

    // Exponential Signal
    private double decayRate = 1.0;

    // Chirp Signal
    private double chirpStartFreq = 1.0;
    private double chirpEndFreq = 12.0;

    // Random Signal
    private double randomMin = -1.0;
    private double randomMax = 1.0;

    // Gaussian Noise
    private double gaussianMean = 0.0;
    private double gaussianStdDev = 1.0;

    // Top-level Wave Option (configured alongside Signal Type and Noise Option)
    private WaveOption waveOption = WaveOption.NONE;
    private double waveAmplitude = 0.50; // Secondary wave amplitude (V)
    private double waveFrequency = 5.0;  // Secondary wave frequency (Hz)

    // Top-level Noise Option (configured alongside Signal Type)
    private NoiseOption noiseOption = NoiseOption.NONE;
    private double noiseLevel = 0.10; // Noise amplitude / standard deviation (V)

    // Top-level Custom Option (Formula replace or superimpose)
    private CustomOption customOption = CustomOption.NONE;

    // Top-level CSV / File Option (CSV replace or superimpose)
    private CsvOption csvOption = CsvOption.NONE;

    // Custom Formula
    private String formula = "A * sin(2 * pi * f * t) + offset";

    // CSV Replay
    private File csvFile;
    private int csvTimeColumn = 0;
    private int csvValueColumn = 1;

    // A2D (Analog-to-Digital Converter) Stage
    private boolean a2dEnabled = false;
    private int a2dBitDepth = 8;
    private float a2dVMin = 0.0f;
    private float a2dVMax = 5.0f;
    private boolean a2dOutputDigitalCodes = false;
    private boolean a2dUseSliderValue = false;
    private float a2dSliderVoltage = 2.5f;

    public SignalParameters() {
    }

    public SignalType getSignalType() {
        return signalType;
    }

    public void setSignalType(SignalType signalType) {
        this.signalType = signalType != null ? signalType : SignalType.STEP;
    }

    public String getSignalName() {
        return signalName;
    }

    public void setSignalName(String signalName) {
        this.signalName = signalName != null ? signalName.trim() : "unnamed";
    }

    public double getSampleRate() {
        return sampleRate;
    }

    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
    }

    public double getDuration() {
        return duration;
    }

    public void setDuration(double duration) {
        this.duration = duration;
    }

    public int getTotalSamples() {
        return (int) Math.round(sampleRate * duration);
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit != null ? unit.trim() : "";
    }

    public double getAmplitude() {
        return amplitude;
    }

    public void setAmplitude(double amplitude) {
        this.amplitude = amplitude;
    }

    public double getFrequency() {
        return frequency;
    }

    public void setFrequency(double frequency) {
        this.frequency = frequency;
    }

    public double getPhase() {
        return phase;
    }

    public void setPhase(double phase) {
        this.phase = phase;
    }

    public double getPhaseRadians() {
        return Math.toRadians(phase);
    }

    public double getOffset() {
        return offset;
    }

    public void setOffset(double offset) {
        this.offset = offset;
    }

    public double getDutyCycle() {
        return dutyCycle;
    }

    public void setDutyCycle(double dutyCycle) {
        this.dutyCycle = Math.max(0.01, Math.min(0.99, dutyCycle));
    }

    public double getStepInitial() {
        return stepInitial;
    }

    public void setStepInitial(double stepInitial) {
        this.stepInitial = stepInitial;
    }

    public double getStepFinal() {
        return stepFinal;
    }

    public void setStepFinal(double stepFinal) {
        this.stepFinal = stepFinal;
    }

    public double getStepTime() {
        return stepTime;
    }

    public void setStepTime(double stepTime) {
        this.stepTime = stepTime;
    }

    public double getRampStart() {
        return rampStart;
    }

    public void setRampStart(double rampStart) {
        this.rampStart = rampStart;
    }

    public double getRampEnd() {
        return rampEnd;
    }

    public void setRampEnd(double rampEnd) {
        this.rampEnd = rampEnd;
    }

    public double getRampDuration() {
        return rampDuration;
    }

    public void setRampDuration(double rampDuration) {
        this.rampDuration = rampDuration;
    }

    public double getRandomMin() {
        return randomMin;
    }

    public void setRandomMin(double randomMin) {
        this.randomMin = randomMin;
    }

    public double getRandomMax() {
        return randomMax;
    }

    public void setRandomMax(double randomMax) {
        this.randomMax = randomMax;
    }

    public double getGaussianMean() {
        return gaussianMean;
    }

    public void setGaussianMean(double gaussianMean) {
        this.gaussianMean = gaussianMean;
    }

    public double getGaussianStdDev() {
        return gaussianStdDev;
    }

    public void setGaussianStdDev(double gaussianStdDev) {
        this.gaussianStdDev = gaussianStdDev;
    }

    public double getPulseStart() {
        return pulseStart;
    }

    public void setPulseStart(double pulseStart) {
        this.pulseStart = pulseStart;
    }

    public double getPulseWidth() {
        return pulseWidth;
    }

    public void setPulseWidth(double pulseWidth) {
        this.pulseWidth = pulseWidth;
    }

    public double getDecayRate() {
        return decayRate;
    }

    public void setDecayRate(double decayRate) {
        this.decayRate = decayRate;
    }

    public double getChirpStartFreq() {
        return chirpStartFreq;
    }

    public void setChirpStartFreq(double chirpStartFreq) {
        this.chirpStartFreq = chirpStartFreq;
    }

    public double getChirpEndFreq() {
        return chirpEndFreq;
    }

    public void setChirpEndFreq(double chirpEndFreq) {
        this.chirpEndFreq = chirpEndFreq;
    }

    public NoiseOption getNoiseOption() {
        return noiseOption != null ? noiseOption : NoiseOption.NONE;
    }

    public void setNoiseOption(NoiseOption noiseOption) {
        this.noiseOption = (noiseOption != null) ? noiseOption : NoiseOption.NONE;
    }

    public boolean isAddNoise() {
        return getNoiseOption() != NoiseOption.NONE;
    }

    public void setAddNoise(boolean addNoise) {
        if (addNoise) {
            if (this.noiseOption == NoiseOption.NONE) {
                this.noiseOption = NoiseOption.GAUSSIAN;
            }
        } else {
            this.noiseOption = NoiseOption.NONE;
        }
    }

    public double getNoiseLevel() {
        return noiseLevel;
    }

    public void setNoiseLevel(double noiseLevel) {
        this.noiseLevel = Math.max(0.0, noiseLevel);
    }

    public String getNoiseType() {
        return getNoiseOption().getDisplayName();
    }

    public void setNoiseType(String noiseType) {
        this.noiseOption = NoiseOption.fromDisplayName(noiseType);
    }

    public WaveOption getWaveOption() {
        return waveOption != null ? waveOption : WaveOption.NONE;
    }

    public void setWaveOption(WaveOption waveOption) {
        this.waveOption = (waveOption != null) ? waveOption : WaveOption.NONE;
    }

    public boolean isAddWave() {
        return getWaveOption() != WaveOption.NONE;
    }

    public boolean isWaveActive() {
        return isAddWave();
    }

    public void setAddWave(boolean addWave) {
        if (addWave) {
            if (this.waveOption == WaveOption.NONE) {
                this.waveOption = WaveOption.SINE;
            }
        } else {
            this.waveOption = WaveOption.NONE;
        }
    }

    public double getWaveAmplitude() {
        return waveAmplitude;
    }

    public void setWaveAmplitude(double waveAmplitude) {
        this.waveAmplitude = waveAmplitude;
    }

    public double getWaveFrequency() {
        return waveFrequency;
    }

    public void setWaveFrequency(double waveFrequency) {
        this.waveFrequency = waveFrequency;
    }

    public String getWaveType() {
        return getWaveOption().getDisplayName();
    }

    public void setWaveType(String waveType) {
        this.waveOption = WaveOption.fromDisplayName(waveType);
    }

    public String getFormula() {
        return formula;
    }

    public void setFormula(String formula) {
        this.formula = formula != null ? formula.trim() : "";
    }

    public File getCsvFile() {
        return csvFile;
    }

    public void setCsvFile(File csvFile) {
        this.csvFile = csvFile;
    }

    public int getCsvTimeColumn() {
        return csvTimeColumn;
    }

    public void setCsvTimeColumn(int csvTimeColumn) {
        this.csvTimeColumn = csvTimeColumn;
    }

    public int getCsvValueColumn() {
        return csvValueColumn;
    }

    public void setCsvValueColumn(int csvValueColumn) {
        this.csvValueColumn = csvValueColumn;
    }

    public CustomOption getCustomOption() {
        return customOption != null ? customOption : CustomOption.NONE;
    }

    public void setCustomOption(CustomOption customOption) {
        this.customOption = customOption != null ? customOption : CustomOption.NONE;
    }

    public boolean isCustomActive() {
        return getCustomOption() != CustomOption.NONE;
    }

    public CsvOption getCsvOption() {
        return csvOption != null ? csvOption : CsvOption.NONE;
    }

    public void setCsvOption(CsvOption csvOption) {
        this.csvOption = csvOption != null ? csvOption : CsvOption.NONE;
    }

    public boolean isCsvActive() {
        return getCsvOption() != CsvOption.NONE;
    }

    public boolean isA2dEnabled() {
        return a2dEnabled;
    }

    public void setA2dEnabled(boolean a2dEnabled) {
        this.a2dEnabled = a2dEnabled;
    }

    public int getA2dBitDepth() {
        return a2dBitDepth;
    }

    public void setA2dBitDepth(int a2dBitDepth) {
        this.a2dBitDepth = Math.max(1, Math.min(32, a2dBitDepth));
    }

    public float getA2dVMin() {
        return a2dVMin;
    }

    public void setA2dVMin(float a2dVMin) {
        this.a2dVMin = a2dVMin;
    }

    public float getA2dVMax() {
        return a2dVMax;
    }

    public void setA2dVMax(float a2dVMax) {
        this.a2dVMax = a2dVMax;
    }

    public boolean isA2dOutputDigitalCodes() {
        return a2dOutputDigitalCodes;
    }

    public void setA2dOutputDigitalCodes(boolean a2dOutputDigitalCodes) {
        this.a2dOutputDigitalCodes = a2dOutputDigitalCodes;
    }

    public boolean isA2dUseSliderValue() {
        return a2dUseSliderValue;
    }

    public void setA2dUseSliderValue(boolean a2dUseSliderValue) {
        this.a2dUseSliderValue = a2dUseSliderValue;
    }

    public float getA2dSliderVoltage() {
        return a2dSliderVoltage;
    }

    public void setA2dSliderVoltage(float a2dSliderVoltage) {
        this.a2dSliderVoltage = a2dSliderVoltage;
    }

    /**
     * Validates configuration parameters based on the current signal type.
     *
     * @return list of error messages, or empty list if valid
     */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();

        if (signalName == null || signalName.isBlank()) {
            errors.add("Signal name cannot be empty.");
        }

        if (csvOption != CsvOption.REPLACE) {
            if (sampleRate <= 0) {
                errors.add("Sampling rate must be greater than 0 Hz.");
            }
            if (duration <= 0) {
                errors.add("Duration must be greater than 0 seconds.");
            }
            if (getTotalSamples() <= 0) {
                errors.add("Calculated sample count must be greater than 0.");
            }
        }

        if (isAddWave()) {
            if (waveAmplitude < 0) {
                errors.add("Wave amplitude must be non-negative.");
            }
            if (waveFrequency <= 0) {
                errors.add("Wave frequency must be greater than 0 Hz.");
            }
        }

        if (isAddNoise() && noiseLevel < 0) {
            errors.add("Noise injection level must be non-negative.");
        }

        if (isCustomActive()) {
            if (formula == null || formula.isBlank()) {
                errors.add("Custom formula cannot be empty when Custom Option is enabled.");
            } else {
                String syntaxErr = FormulaParser.validate(formula);
                if (syntaxErr != null) {
                    errors.add("Custom formula error: " + syntaxErr);
                }
            }
        }

        if (isCsvActive()) {
            if (csvFile == null) {
                errors.add("Please select a CSV file for CSV Option.");
            } else if (!csvFile.exists() || !csvFile.isFile() || !csvFile.canRead()) {
                errors.add("CSV file does not exist or is not readable: " + csvFile.getAbsolutePath());
            }
        }

        if (a2dEnabled && a2dVMax <= a2dVMin) {
            errors.add("A2D voltage range invalid: Vmax (" + a2dVMax + " V) must be greater than Vmin (" + a2dVMin + " V).");
        }

        switch (signalType) {
            case STEP -> {
                if (stepTime < 0 || stepTime > duration) {
                    errors.add("Step time (" + stepTime + " s) must be between 0 and duration (" + duration + " s).");
                }
            }
            case RAMP -> {
                if (rampDuration <= 0) {
                    errors.add("Ramp duration must be greater than 0 s.");
                }
            }
            case PULSE -> {
                if (pulseStart < 0 || pulseStart > duration) {
                    errors.add("Pulse start (" + pulseStart + " s) must be between 0 and duration (" + duration + " s).");
                }
                if (pulseWidth <= 0) {
                    errors.add("Pulse width must be greater than 0 s.");
                }
            }
            case EXPONENTIAL -> {
                // Decay rate and amplitude can be positive or negative
            }
            case CONSTANT -> {
                // Constant offset is always valid
            }
            case SINE, SQUARE -> {
                if (frequency <= 0) {
                    errors.add("Frequency must be greater than 0 Hz.");
                }
            }
            case CHIRP -> {
                if (chirpStartFreq < 0) {
                    errors.add("Chirp start frequency must be non-negative.");
                }
                if (chirpEndFreq <= 0) {
                    errors.add("Chirp end frequency must be greater than 0 Hz.");
                }
            }
        }

        return errors;
    }
}
