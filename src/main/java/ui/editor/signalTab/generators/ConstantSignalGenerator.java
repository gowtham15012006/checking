package ui.editor.signalTab.generators;

import java.util.Arrays;

/**
 * Generates a Constant (DC) Signal:
 * value = constant value (offset)
 */
public class ConstantSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double val = params.getOffset();
        Arrays.fill(samples, val);
        return samples;
    }
}
