package ui.editor.signalTab.generators;

import java.util.Random;

/**
 * Generates Gaussian Noise (normal distribution) with configurable mean and standard deviation:
 * value = mean + stdDev * nextGaussian() + offset
 */
public class GaussianNoiseGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double mean = params.getGaussianMean();
        double stdDev = params.getGaussianStdDev();
        double offset = params.getOffset();
        Random rng = new Random();

        for (int i = 0; i < n; i++) {
            samples[i] = mean + stdDev * rng.nextGaussian() + offset;
        }
        return samples;
    }
}
