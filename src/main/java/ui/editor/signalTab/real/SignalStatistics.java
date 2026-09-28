package ui.editor.signalTab.real;

import java.util.Locale;

/**
 * Computes statistical metrics across acquired signal sample arrays.
 */
public record SignalStatistics(
        double min,
        double max,
        double mean,
        double rms,
        double stdDev,
        double peakToPeak,
        int sampleCount,
        double durationSec,
        double sampleRate
) {

    public static final SignalStatistics EMPTY = new SignalStatistics(0, 0, 0, 0, 0, 0, 0, 0, 1.0);

    public static SignalStatistics calculate(double[] samples, double sampleRate) {
        if (samples == null || samples.length == 0) {
            return EMPTY;
        }

        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            double[] stats = ui.editor.signalTab.nativebridge.NativeSignalBridge.calculateStatistics(samples, sampleRate);
            if (stats != null && stats.length >= 9) {
                return new SignalStatistics(
                        stats[0], // min
                        stats[1], // max
                        stats[2], // mean
                        stats[3], // rms
                        stats[4], // stdDev
                        stats[5], // peakToPeak
                        (int) stats[6], // sampleCount
                        stats[7], // durationSec
                        stats[8]  // sampleRate
                );
            }
        }

        int n = samples.length;
        double min = samples[0];
        double max = samples[0];
        double sum = 0.0;
        double sumSquares = 0.0;

        for (double s : samples) {
            if (s < min) min = s;
            if (s > max) max = s;
            sum += s;
            sumSquares += s * s;
        }

        double mean = sum / n;
        double rms = Math.sqrt(sumSquares / n);

        double varianceSum = 0.0;
        for (double s : samples) {
            double diff = s - mean;
            varianceSum += diff * diff;
        }
        double stdDev = Math.sqrt(varianceSum / n);
        double peakToPeak = max - min;
        double effectiveRate = sampleRate > 0 ? sampleRate : 1.0;
        double duration = n / effectiveRate;

        return new SignalStatistics(min, max, mean, rms, stdDev, peakToPeak, n, duration, effectiveRate);
    }

    public String formatSummary(String unit) {
        String u = (unit != null && !unit.isBlank()) ? " " + unit : "";
        return String.format(Locale.ROOT,
                "Samples: %,d | Duration: %.3f s @ %.0f Hz | Min: %.3f%s | Max: %.3f%s | Mean: %.3f%s | RMS: %.3f%s | StdDev: %.3f%s | Pk-Pk: %.3f%s",
                sampleCount, durationSec, sampleRate, min, u, max, u, mean, u, rms, u, stdDev, u, peakToPeak, u);
    }
}
