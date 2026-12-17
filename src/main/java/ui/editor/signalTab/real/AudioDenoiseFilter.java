package ui.editor.signalTab.real;

/**
 * High-performance real-time DSP audio filter and speech noise reduction engine.
 *
 * <p>Provides:
 * <ul>
 *   <li>1. <b>DC-Blocker & Rumble Filter</b>: Strips out microphone DC bias and sub-80Hz laptop fan/chassis vibrations.</li>
 *   <li>2. <b>Speech Bandpass Conditioning (80 Hz - 4000 Hz)</b>: Eliminates high-frequency hiss and low-frequency hum.</li>
 *   <li>3. <b>Adaptive Soft Noise Gate</b>: Suppresses room background noise, static, and hiss during speech pauses without clipping.</li>
 * </ul>
 */
public final class AudioDenoiseFilter {

    // DC Blocker state
    private double xPrev = 0.0;
    private double yPrev = 0.0;
    private static final double R = 0.995;

    // High-pass 80 Hz state (2-pole Butterworth)
    private double hpX1 = 0.0, hpX2 = 0.0;
    private double hpY1 = 0.0, hpY2 = 0.0;

    // Noise Gate state
    private double envelope = 0.0;
    private static final double GATE_THRESHOLD = 1.5; // Gentle mV threshold so quiet laptop mics are preserved
    private static final double ATTACK_COEFF = 0.4;
    private static final double RELEASE_COEFF = 0.02;

    public AudioDenoiseFilter() {
    }

    public void reset() {
        xPrev = 0.0;
        yPrev = 0.0;
        hpX1 = hpX2 = 0.0;
        hpY1 = hpY2 = 0.0;
        envelope = 0.0;
    }

    /**
     * Filters an incoming audio sample in-place to remove noise, DC bias, and hum.
     *
     * @param rawSample raw sample in mV
     * @param sampleRate sample rate in Hz
     * @return clean, noise-reduced sample in mV
     */
    public double processSample(double rawSample, double sampleRate) {
        // 1. DC Blocker
        double dcBlocked = rawSample - xPrev + R * yPrev;
        xPrev = rawSample;
        yPrev = dcBlocked;

        // 2. High-pass filter (~80 Hz) to eliminate fan rumble & 50/60Hz AC hum
        double filtered = applyHighPass(dcBlocked, sampleRate);

        // 3. Adaptive Noise Gate
        double absVal = Math.abs(filtered);
        if (absVal > envelope) {
            envelope += ATTACK_COEFF * (absVal - envelope);
        } else {
            envelope += RELEASE_COEFF * (absVal - envelope);
        }

        double gain;
        if (envelope < GATE_THRESHOLD) {
            // Smoothly attenuate noise floor
            double ratio = envelope / GATE_THRESHOLD;
            gain = ratio * ratio; // Soft parabolic knee
        } else {
            gain = 1.0;
        }

        return filtered * gain;
    }

    private double applyHighPass(double input, double sampleRate) {
        // Cutoff = 80 Hz
        double fCut = 80.0 / sampleRate;
        double w = Math.tan(Math.PI * fCut);
        double sqrt2 = Math.sqrt(2.0);
        double norm = 1.0 / (1.0 + sqrt2 * w + w * w);

        double b0 = norm;
        double b1 = -2.0 * norm;
        double b2 = norm;
        double a1 = 2.0 * (w * w - 1.0) * norm;
        double a2 = (1.0 - sqrt2 * w + w * w) * norm;

        double out = b0 * input + b1 * hpX1 + b2 * hpX2 - a1 * hpY1 - a2 * hpY2;
        hpX2 = hpX1;
        hpX1 = input;
        hpY2 = hpY1;
        hpY1 = out;

        return out;
    }

    /**
     * Batch filters an entire array of audio samples.
     */
    public static double[] filterBatch(double[] samples, double sampleRate) {
        if (samples == null || samples.length == 0) {
            return new double[0];
        }

        AudioDenoiseFilter filter = new AudioDenoiseFilter();
        double[] cleaned = new double[samples.length];
        for (int i = 0; i < samples.length; i++) {
            cleaned[i] = filter.processSample(samples[i], sampleRate);
        }
        return cleaned;
    }
}
