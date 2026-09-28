package ui.editor.signalTab.generators;

/**
 * Generator for rectangular pulse / impulse signals.
 */
public class PulseSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 3);
            if (nativeRes != null) return nativeRes;
        }

        int totalSamples = params.getTotalSamples();
        double[] samples = new double[totalSamples];
        double rate = params.getSampleRate();
        double start = params.getPulseStart();
        double width = params.getPulseWidth();
        double amp = params.getAmplitude();
        double offset = params.getOffset();

        for (int i = 0; i < totalSamples; i++) {
            double t = i / rate;
            if (t >= start && t < (start + width)) {
                samples[i] = offset + amp;
            } else {
                samples[i] = offset;
            }
        }
        return samples;
    }
}
