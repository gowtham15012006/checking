package ui.editor.signalTab.generators;

/**
 * Generator for exponential decay / growth signals.
 */
public class ExponentialSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 4);
            if (nativeRes != null) return nativeRes;
        }

        int totalSamples = params.getTotalSamples();
        double[] samples = new double[totalSamples];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double decay = params.getDecayRate();
        double offset = params.getOffset();

        for (int i = 0; i < totalSamples; i++) {
            double t = i / rate;
            samples[i] = offset + amp * Math.exp(-decay * t);
        }
        return samples;
    }
}
