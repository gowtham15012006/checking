package ui.editor.signalTab.generators;

/**
 * Generates a mathematically correct Sawtooth Wave:
 * Ramps linearly from -amplitude to +amplitude over each period.
 */
public class SawtoothWaveGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double amp = params.getAmplitude();
        double freq = params.getFrequency();
        double phaseDeg = params.getPhase();
        double offset = params.getOffset();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            double cycle = (freq * t + phaseDeg / 360.0) % 1.0;
            if (cycle < 0) cycle += 1.0;
            double val = amp * (2.0 * cycle - 1.0);
            samples[i] = val + offset;
        }
        return samples;
    }
}
