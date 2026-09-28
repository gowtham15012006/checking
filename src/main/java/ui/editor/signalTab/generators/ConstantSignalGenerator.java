package ui.editor.signalTab.generators;

import java.util.Arrays;

/**
 * Generates a Constant (DC) Signal:
 * value = constant value (offset)
 */
public class ConstantSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 2);
            if (nativeRes != null) return nativeRes;
        }

        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double val = params.getOffset();
        Arrays.fill(samples, val);
        return samples;
    }
}
