package ui.editor.signalTab.generators;

/**
 * Generates a mathematically correct Square Wave:
 * value = (cycle < dutyCycle ? amplitude : -amplitude) + offset
 */
public class SquareWaveGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 6);
            if (nativeRes != null) return nativeRes;
        }

        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double freq = params.getFrequency();
        double phaseDeg = params.getPhase();
        double offset = params.getOffset();
        double duty = params.getDutyCycle();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            double cycle = (freq * t + phaseDeg / 360.0) % 1.0;
            if (cycle < 0) cycle += 1.0;
            double val = (cycle < duty) ? amp : -amp;
            samples[i] = val + offset;
        }
        return samples;
    }
}
