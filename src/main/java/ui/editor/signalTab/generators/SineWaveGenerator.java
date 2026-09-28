package ui.editor.signalTab.generators;

/**
 * Generates a mathematically correct Sine Wave:
 * value = amplitude * sin(2π * frequency * t + phase) + offset
 */
public class SineWaveGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 5);
            if (nativeRes != null) return nativeRes;
        }

        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double freq = params.getFrequency();
        double phaseRad = params.getPhaseRadians();
        double offset = params.getOffset();

        double twoPiFreq = 2.0 * Math.PI * freq;
        for (int i = 0; i < n; i++) {
            double t = i / rate;
            samples[i] = amp * Math.sin(twoPiFreq * t + phaseRad) + offset;
        }
        return samples;
    }
}
