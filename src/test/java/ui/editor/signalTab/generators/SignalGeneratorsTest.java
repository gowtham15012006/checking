package ui.editor.signalTab.generators;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class SignalGeneratorsTest {

    @Test
    public void testSineSignalType() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.SINE);
        params.setAmplitude(2.0);
        params.setFrequency(5.0);
        params.setPhase(0.0);
        params.setOffset(0.5);
        params.setSampleRate(100.0);
        params.setDuration(2.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertEquals(200, result.samples().length);
        assertEquals(0.5, result.samples()[0], 1e-6);
    }

    @Test
    public void testSquareSignalType() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.SQUARE);
        params.setAmplitude(1.5);
        params.setFrequency(1.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);
        params.setDutyCycle(0.5);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertEquals(100, result.samples().length);
        assertEquals(1.5, result.samples()[10], 1e-6);
        assertEquals(-1.5, result.samples()[75], 1e-6);
    }

    @Test
    public void testChirpSignalType() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.CHIRP);
        params.setAmplitude(1.0);
        params.setChirpStartFreq(1.0);
        params.setChirpEndFreq(12.0);
        params.setOffset(0.0);
        params.setSampleRate(100.0);
        params.setDuration(2.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertEquals(200, result.samples().length);
        assertEquals(0.0, result.samples()[0], 1e-6);
    }

    @Test
    public void testSineWaveGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setAmplitude(2.0);
        params.setFrequency(5.0);
        params.setPhase(0.0);
        params.setOffset(0.5);
        params.setSampleRate(100.0);
        params.setDuration(2.0);

        double[] samples = new SineWaveGenerator().generate(params);

        assertEquals(200, samples.length);
        // At t = 0: 2.0 * sin(0) + 0.5 = 0.5
        assertEquals(0.5, samples[0], 1e-6);
    }

    @Test
    public void testSquareWaveGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setAmplitude(1.5);
        params.setFrequency(1.0);
        params.setPhase(0.0);
        params.setOffset(0.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);
        params.setDutyCycle(0.5);

        double[] samples = new SquareWaveGenerator().generate(params);

        assertEquals(100, samples.length);
        // First half cycle should be +1.5, second half should be -1.5
        assertEquals(1.5, samples[10], 1e-6);
        assertEquals(-1.5, samples[75], 1e-6);
    }

    @Test
    public void testTriangleWaveGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setAmplitude(1.0);
        params.setFrequency(1.0);
        params.setPhase(0.0);
        params.setOffset(0.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);

        double[] samples = new TriangleWaveGenerator().generate(params);

        assertEquals(100, samples.length);
        assertEquals(-1.0, samples[0], 0.05);
        assertEquals(1.0, samples[50], 0.05);
    }

    @Test
    public void testSawtoothWaveGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setAmplitude(2.0);
        params.setFrequency(1.0);
        params.setPhase(0.0);
        params.setOffset(0.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);

        double[] samples = new SawtoothWaveGenerator().generate(params);

        assertEquals(100, samples.length);
        assertEquals(-2.0, samples[0], 0.05);
        assertEquals(0.0, samples[50], 0.05);
    }

    @Test
    public void testConstantSignalGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.CONSTANT);
        params.setOffset(3.14159);
        params.setSampleRate(50.0);
        params.setDuration(2.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(100, samples.length);
        for (double s : samples) {
            assertEquals(3.14159, s, 1e-9);
        }
    }

    @Test
    public void testStepSignalGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.STEP);
        params.setStepInitial(0.0);
        params.setStepFinal(5.0);
        params.setStepTime(1.0);
        params.setOffset(0.0);
        params.setSampleRate(10.0);
        params.setDuration(2.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(20, samples.length);
        // Before step time 1.0 s (samples 0 to 9)
        assertEquals(0.0, samples[5], 1e-6);
        // At and after step time 1.0 s (samples 10 to 19)
        assertEquals(5.0, samples[10], 1e-6);
        assertEquals(5.0, samples[19], 1e-6);
    }

    @Test
    public void testRampSignalGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.RAMP);
        params.setRampStart(0.0);
        params.setRampEnd(10.0);
        params.setRampDuration(5.0);
        params.setSampleRate(10.0);
        params.setDuration(10.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(100, samples.length);
        assertEquals(0.0, samples[0], 1e-6);
        // Midpoint of ramp at t = 2.5 s (index 25)
        assertEquals(5.0, samples[25], 0.1);
        // At t = 5.0 s (index 50) and beyond
        assertEquals(10.0, samples[50], 0.1);
        assertEquals(10.0, samples[90], 0.1);
    }

    @Test
    public void testPulseSignalGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.PULSE);
        params.setAmplitude(3.0);
        params.setPulseStart(1.0);
        params.setPulseWidth(2.0);
        params.setOffset(1.0);
        params.setSampleRate(10.0);
        params.setDuration(5.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(50, samples.length);
        // t = 0.5 (index 5, before pulse): 1.0 (offset)
        assertEquals(1.0, samples[5], 1e-6);
        // t = 2.0 (index 20, inside pulse [1.0, 3.0]): 1.0 + 3.0 = 4.0
        assertEquals(4.0, samples[20], 1e-6);
        // t = 4.0 (index 40, after pulse): 1.0 (offset)
        assertEquals(1.0, samples[40], 1e-6);
    }

    @Test
    public void testExponentialSignalGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.EXPONENTIAL);
        params.setAmplitude(2.0);
        params.setDecayRate(1.0);
        params.setOffset(0.5);
        params.setSampleRate(10.0);
        params.setDuration(3.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(30, samples.length);
        // t = 0: 0.5 + 2.0 * exp(0) = 2.5
        assertEquals(2.5, samples[0], 1e-6);
        // t = 1.0 (index 10): 0.5 + 2.0 * exp(-1.0)
        double expected = 0.5 + 2.0 * Math.exp(-1.0);
        assertEquals(expected, samples[10], 1e-5);
    }

    @Test
    public void testRandomSignalGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setRandomMin(-5.0);
        params.setRandomMax(5.0);
        params.setOffset(0.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);

        double[] samples = new RandomSignalGenerator().generate(params);

        assertEquals(100, samples.length);
        for (double s : samples) {
            assertTrue(s >= -5.0 && s <= 5.0, "Sample " + s + " out of range [-5, 5]");
        }
    }

    @Test
    public void testGaussianNoiseGeneratorDirect() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setGaussianMean(10.0);
        params.setGaussianStdDev(2.0);
        params.setSampleRate(1000.0);
        params.setDuration(1.0);

        double[] samples = new GaussianNoiseGenerator().generate(params);

        assertEquals(1000, samples.length);
        double sum = 0.0;
        for (double s : samples) sum += s;
        double mean = sum / samples.length;
        assertEquals(10.0, mean, 0.5);
    }

    @Test
    public void testNoiseOptionEnum() {
        assertEquals(NoiseOption.GAUSSIAN, NoiseOption.fromDisplayName("Gaussian (White Noise)"));
        assertEquals(NoiseOption.UNIFORM, NoiseOption.fromDisplayName("Uniform"));
        assertEquals(NoiseOption.SENSOR_DRIFT, NoiseOption.fromDisplayName("drift"));
        assertEquals(NoiseOption.NONE, NoiseOption.fromDisplayName("None (Clean Waveform)"));
    }

    @Test
    public void testAdditiveNoiseOnPureSignal() throws Exception {
        SignalParameters cleanParams = new SignalParameters();
        cleanParams.setSignalType(SignalType.STEP);
        cleanParams.setStepInitial(1.0);
        cleanParams.setStepFinal(5.0);
        cleanParams.setStepTime(0.5);
        cleanParams.setSampleRate(1000.0);
        cleanParams.setDuration(1.0);
        cleanParams.setNoiseOption(NoiseOption.NONE);

        ArtificialSignalGenerator.GeneratedSignalResult cleanResult = ArtificialSignalGenerator.generate(cleanParams);

        SignalParameters noisyParams = new SignalParameters();
        noisyParams.setSignalType(SignalType.STEP);
        noisyParams.setStepInitial(1.0);
        noisyParams.setStepFinal(5.0);
        noisyParams.setStepTime(0.5);
        noisyParams.setSampleRate(1000.0);
        noisyParams.setDuration(1.0);
        noisyParams.setNoiseOption(NoiseOption.GAUSSIAN);
        noisyParams.setNoiseLevel(0.3);

        ArtificialSignalGenerator.GeneratedSignalResult noisyResult = ArtificialSignalGenerator.generate(noisyParams);

        assertEquals(cleanResult.samples().length, noisyResult.samples().length);

        boolean anyDifferent = false;
        for (int i = 0; i < cleanResult.samples().length; i++) {
            if (Math.abs(cleanResult.samples()[i] - noisyResult.samples()[i]) > 0.001) {
                anyDifferent = true;
                break;
            }
        }
        assertTrue(anyDifferent, "Additive noise should alter sample values.");
    }

    @Test
    public void testWaveOptionSuperpositionOnPureSignal() throws Exception {
        SignalParameters cleanParams = new SignalParameters();
        cleanParams.setSignalType(SignalType.CONSTANT);
        cleanParams.setOffset(2.0);
        cleanParams.setSampleRate(100.0);
        cleanParams.setDuration(1.0);
        cleanParams.setWaveOption(WaveOption.NONE);

        ArtificialSignalGenerator.GeneratedSignalResult cleanResult = ArtificialSignalGenerator.generate(cleanParams);

        SignalParameters modParams = new SignalParameters();
        modParams.setSignalType(SignalType.CONSTANT);
        modParams.setOffset(2.0);
        modParams.setSampleRate(100.0);
        modParams.setDuration(1.0);
        modParams.setWaveOption(WaveOption.SINE);
        modParams.setWaveAmplitude(0.5);
        modParams.setWaveFrequency(10.0);

        ArtificialSignalGenerator.GeneratedSignalResult modResult = ArtificialSignalGenerator.generate(modParams);

        assertEquals(cleanResult.samples().length, modResult.samples().length);
        // At t=0: 2.0 + 0.5*sin(0) = 2.0
        assertEquals(2.0, modResult.samples()[0], 1e-6);

        // Peak and RMS should change due to superimposed wave
        assertTrue(modResult.peak() > cleanResult.peak() - 0.05);

        boolean altered = false;
        for (int i = 0; i < cleanResult.samples().length; i++) {
            if (Math.abs(cleanResult.samples()[i] - modResult.samples()[i]) > 0.01) {
                altered = true;
                break;
            }
        }
        assertTrue(altered, "Wave option must superimpose onto base signal samples.");
    }

    @Test
    public void testWaveOptionSquareOnConstant() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.CONSTANT);
        params.setOffset(2.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);
        params.setWaveOption(WaveOption.SQUARE);
        params.setWaveAmplitude(1.0);
        params.setWaveFrequency(1.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(100, samples.length);
        // 2.0 + 1.0 = 3.0 during first half, 2.0 - 1.0 = 1.0 during second half
        assertEquals(3.0, samples[10], 1e-6);
        assertEquals(1.0, samples[75], 1e-6);
    }

    @Test
    public void testWaveOptionValidation() {
        SignalParameters params = new SignalParameters();
        params.setSignalName("TestWaveVal");
        params.setSignalType(SignalType.STEP);
        params.setWaveOption(WaveOption.TRIANGLE);
        params.setWaveAmplitude(-0.5);
        assertFalse(params.validate().isEmpty());

        params.setWaveAmplitude(0.5);
        params.setWaveFrequency(-2.0);
        assertFalse(params.validate().isEmpty());

        params.setWaveFrequency(5.0);
        assertTrue(params.validate().isEmpty());
    }

    @Test
    public void testInvalidParametersHandling() {
        SignalParameters params = new SignalParameters();
        params.setSignalName("");
        assertFalse(params.validate().isEmpty());

        params.setSignalName("Test");
        params.setSampleRate(-10);
        assertFalse(params.validate().isEmpty());

        params.setSampleRate(100);
        params.setDuration(0);
        assertFalse(params.validate().isEmpty());

        params.setDuration(5);
        params.setSignalType(SignalType.STEP);
        params.setStepTime(10.0); // stepTime > duration
        assertFalse(params.validate().isEmpty());
    }

    @Test
    public void testCsvReplaySignalGenerator(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        java.io.File file = tempDir.resolve("replay_test.csv").toFile();
        try (java.io.FileWriter w = new java.io.FileWriter(file)) {
            w.write("time,value\n");
            w.write("0.0,1.0\n");
            w.write("0.1,2.0\n");
            w.write("0.2,3.0\n");
        }

        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.STEP);
        params.setCsvOption(CsvOption.REPLACE);
        params.setCsvFile(file);
        params.setSampleRate(10.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertEquals(3, result.samples().length);
        assertEquals(1.0, result.samples()[0], 1e-6);
        assertEquals(2.0, result.samples()[1], 1e-6);
        assertEquals(3.0, result.samples()[2], 1e-6);
    }

    @Test
    public void testCustomOptionReplace() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.STEP);
        params.setCustomOption(CustomOption.REPLACE);
        params.setFormula("3.0 * t");
        params.setSampleRate(10.0);
        params.setDuration(1.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(10, samples.length);
        assertEquals(0.0, samples[0], 1e-6);
        assertEquals(0.3, samples[1], 1e-6);
    }

    @Test
    public void testCustomOptionAdditive() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.CONSTANT);
        params.setOffset(2.0);
        params.setCustomOption(CustomOption.ADDITIVE);
        params.setFormula("1.5");
        params.setSampleRate(10.0);
        params.setDuration(1.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        double[] samples = result.samples();

        assertEquals(10, samples.length);
        assertEquals(3.5, samples[0], 1e-6);
        assertEquals(3.5, samples[5], 1e-6);
    }

    @Test
    public void testCsvOptionReplaceAndAdditive(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        java.io.File file = tempDir.resolve("opt_test.csv").toFile();
        try (java.io.FileWriter w = new java.io.FileWriter(file)) {
            w.write("time,value\n");
            w.write("0.0,5.0\n");
            w.write("0.1,6.0\n");
        }

        // Test Replace
        SignalParameters replaceParams = new SignalParameters();
        replaceParams.setSignalType(SignalType.STEP);
        replaceParams.setCsvOption(CsvOption.REPLACE);
        replaceParams.setCsvFile(file);
        replaceParams.setSampleRate(10.0);

        ArtificialSignalGenerator.GeneratedSignalResult repResult = ArtificialSignalGenerator.generate(replaceParams);
        assertEquals(2, repResult.samples().length);
        assertEquals(5.0, repResult.samples()[0], 1e-6);
        assertEquals(6.0, repResult.samples()[1], 1e-6);

        // Test Additive
        SignalParameters addParams = new SignalParameters();
        addParams.setSignalType(SignalType.CONSTANT);
        addParams.setOffset(1.0);
        addParams.setCsvOption(CsvOption.ADDITIVE);
        addParams.setCsvFile(file);
        addParams.setSampleRate(10.0);
        addParams.setDuration(0.2);

        ArtificialSignalGenerator.GeneratedSignalResult addResult = ArtificialSignalGenerator.generate(addParams);
        assertEquals(2, addResult.samples().length);
        assertEquals(6.0, addResult.samples()[0], 1e-6);
        assertEquals(7.0, addResult.samples()[1], 1e-6);
    }

    @Test
    public void testCustomAndCsvOptionValidation() {
        SignalParameters params = new SignalParameters();
        params.setSignalName("TestValidation");
        params.setCustomOption(CustomOption.REPLACE);
        params.setFormula("");
        assertFalse(params.validate().isEmpty());

        params.setFormula("2 * + * 3"); // Invalid syntax
        assertFalse(params.validate().isEmpty());

        params.setFormula("2 * t + 1");
        assertTrue(params.validate().isEmpty());

        params.setCsvOption(CsvOption.REPLACE);
        params.setCsvFile(null);
        assertFalse(params.validate().isEmpty());
    }
}
