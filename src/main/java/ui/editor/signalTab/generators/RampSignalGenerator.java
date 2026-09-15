package ui.editor.signalTab.generators;

/**
 * Generates a Ramp Signal:
 * Ramps linearly from start_value to end_value over ramp_duration, then holds steady.
 */
public class RampSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double vStart = params.getRampStart();
        double vEnd = params.getRampEnd();
        double rampDur = Math.max(0.0001, params.getRampDuration());
        double offset = params.getOffset();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            double progress = Math.min(1.0, t / rampDur);
            double val = vStart + (vEnd - vStart) * progress;
            samples[i] = val + offset;
        }
        return samples;
    }
}
