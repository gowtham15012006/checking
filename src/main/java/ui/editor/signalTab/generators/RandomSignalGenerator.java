package ui.editor.signalTab.generators;

import java.util.Random;

/**
 * Generates bounded uniform Random Signal values:
 * value = randomMin + (randomMax - randomMin) * random + offset
 */
public class RandomSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) {
        int n = params.getTotalSamples();
        double[] samples = new double[n];
        double min = params.getRandomMin();
        double max = params.getRandomMax();
        double offset = params.getOffset();
        double range = max - min;
        Random rng = new Random();

        for (int i = 0; i < n; i++) {
            samples[i] = min + range * rng.nextDouble() + offset;
        }
        return samples;
    }
}
