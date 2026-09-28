package ui.editor.signalTab.generators;

/**
 * Generates a frequency-swept Chirp signal:
 * y(t) = offset + amplitude * sin(2π * (f_start * t + 0.5 * ((f_end - f_start) / duration) * t^2) + phase)
 */
public class ChirpSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] nativeRes = ui.editor.signalTab.nativebridge.NativeSignalBridge.generateSignal(params, 7);
            if (nativeRes != null) return nativeRes;
        }

        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double fStart = params.getChirpStartFreq();
        double fEnd = params.getChirpEndFreq();
        double dur = Math.max(0.001, params.getDuration());
        double sweepRate = (fEnd - fStart) / dur;
        double phaseRad = params.getPhaseRadians();
        double offset = params.getOffset();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            double instantaneousPhase = 2.0 * Math.PI * (fStart * t + 0.5 * sweepRate * t * t) + phaseRad;
            samples[i] = amp * Math.sin(instantaneousPhase) + offset;
        }
        return samples;
    }
}
