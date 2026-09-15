package ui.editor.signalTab.generators;

/**
 * Generates a Step Signal:
 * value = initial_value for t < step_time, final_value for t >= step_time (+ offset)
 */
public class StepSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double rate = params.getSampleRate();
        double vInit = params.getStepInitial();
        double vFinal = params.getStepFinal();
        double stepTime = params.getStepTime();
        double offset = params.getOffset();

        for (int i = 0; i < n; i++) {
            double t = i / rate;
            double val = (t < stepTime) ? vInit : vFinal;
            samples[i] = val + offset;
        }
        return samples;
    }
}
