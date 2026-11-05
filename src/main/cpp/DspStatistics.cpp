#if __has_include("../include/DspStatistics.hpp")
#include "../include/DspStatistics.hpp"
#else
#include "DspStatistics.hpp"
#endif
#include <cmath>
#include <algorithm>
#include <limits>

namespace Astra {

SignalMetrics DspStatistics::calculate(const double* samples, int count, double sampleRate) {
    SignalMetrics m = {};
    if (!samples || count <= 0) {
        m.sampleRate = sampleRate > 0 ? sampleRate : 1.0;
        return m;
    }

    double minVal = samples[0];
    double maxVal = samples[0];
    double sum = 0.0;
    double sumSq = 0.0;
    double peak = 0.0;

    for (int i = 0; i < count; ++i) {
        double s = samples[i];
        if (s < minVal) minVal = s;
        if (s > maxVal) maxVal = s;
        double absS = std::abs(s);
        if (absS > peak) peak = absS;
        sum += s;
        sumSq += s * s;
    }

    double mean = sum / count;
    double rms = std::sqrt(sumSq / count);

    double varianceSum = 0.0;
    for (int i = 0; i < count; ++i) {
        double diff = samples[i] - mean;
        varianceSum += diff * diff;
    }
    double stdDev = std::sqrt(varianceSum / count);
    double peakToPeak = maxVal - minVal;
    double effectiveRate = sampleRate > 0 ? sampleRate : 1.0;
    double duration = static_cast<double>(count) / effectiveRate;
    double crestFactor = (rms > 0.0001) ? (peak / rms) : 1.0;

    m.min = minVal;
    m.max = maxVal;
    m.mean = mean;
    m.rms = rms;
    m.stdDev = stdDev;
    m.peakToPeak = peakToPeak;
    m.peak = peak;
    m.crestFactor = crestFactor;
    m.sampleCount = count;
    m.durationSec = duration;
    m.sampleRate = effectiveRate;

    return m;
}

} // namespace Astra
