package ui.editor.signalTab.generators;

/**
 * Generates numerical waveform samples by evaluating a user-supplied mathematical expression.
 */
public class CustomFormulaGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) throws Exception {
        String formula = params.getFormula();
        if (formula == null || formula.isBlank()) {
            throw new IllegalArgumentException("Custom formula cannot be empty.");
        }

        FormulaParser.CompiledFormula compiled = FormulaParser.parse(formula);
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double freq = params.getFrequency();
        double phaseRad = params.getPhaseRadians();
        double offset = params.getOffset();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            samples[i] = compiled.evaluate(t, amp, freq, phaseRad, offset);
        }
        return samples;
    }
}
