#if __has_include("../include/Generators.hpp")
#include "../include/Generators.hpp"
#else
#include "Generators.hpp"
#endif
#include <cmath>
#include <random>
#include <algorithm>

namespace Astra {

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

void Generators::generate(const SignalParams& params, double* outSamples, int count) {
    if (!outSamples || count <= 0) return;

    switch (params.signalType) {
        case SignalType::Step:
            generateStep(params, outSamples, count);
            break;
        case SignalType::Ramp:
            generateRamp(params, outSamples, count);
            break;
        case SignalType::Constant:
            generateConstant(params, outSamples, count);
            break;
        case SignalType::Pulse:
            generatePulse(params, outSamples, count);
            break;
        case SignalType::Exponential:
            generateExponential(params, outSamples, count);
            break;
        case SignalType::Sine:
            generateSine(params, outSamples, count);
            break;
        case SignalType::Square:
            generateSquare(params, outSamples, count);
            break;
        case SignalType::Triangle:
            generateTriangle(params, outSamples, count);
            break;
        case SignalType::Sawtooth:
            generateSawtooth(params, outSamples, count);
            break;
        case SignalType::Chirp:
            generateChirp(params, outSamples, count);
            break;
        case SignalType::GaussianNoise:
            generateGaussianNoise(params, outSamples, count);
            break;
        case SignalType::Random:
            generateRandom(params, outSamples, count);
            break;
        default:
            generateConstant(params, outSamples, count);
            break;
    }
}

void Generators::generateStep(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double vInit = params.stepInitial;
    double vFinal = params.stepFinal;
    double stepTime = params.stepTime;
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double val = (t < stepTime) ? vInit : vFinal;
        outSamples[i] = val + offset;
    }
}

void Generators::generateRamp(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double vStart = params.rampStart;
    double vEnd = params.rampEnd;
    double rampDur = (std::max)(0.0001, params.rampDuration);
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double progress = (std::min)(1.0, t / rampDur);
        double val = vStart + (vEnd - vStart) * progress;
        outSamples[i] = val + offset;
    }
}

void Generators::generateConstant(const SignalParams& params, double* outSamples, int count) {
    double val = params.offset;
    for (int i = 0; i < count; ++i) {
        outSamples[i] = val;
    }
}

void Generators::generatePulse(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double start = params.pulseStart;
    double width = params.pulseWidth;
    double amp = params.amplitude;
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        if (t >= start && t < (start + width)) {
            outSamples[i] = offset + amp;
        } else {
            outSamples[i] = offset;
        }
    }
}

void Generators::generateExponential(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double decay = params.decayRate;
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        outSamples[i] = offset + amp * std::exp(-decay * t);
    }
}

void Generators::generateSine(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double freq = params.frequency;
    double phaseRad = params.phase * (M_PI / 180.0);
    double offset = params.offset;
    double twoPiFreq = 2.0 * M_PI * freq;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        outSamples[i] = amp * std::sin(twoPiFreq * t + phaseRad) + offset;
    }
}

void Generators::generateSquare(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double freq = params.frequency;
    double phaseDeg = params.phase;
    double offset = params.offset;
    double duty = params.dutyCycle;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double cycle = std::fmod(freq * t + phaseDeg / 360.0, 1.0);
        if (cycle < 0.0) cycle += 1.0;
        double val = (cycle < duty) ? amp : -amp;
        outSamples[i] = val + offset;
    }
}

void Generators::generateTriangle(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double freq = params.frequency;
    double phaseDeg = params.phase;
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double cycle = std::fmod(freq * t + phaseDeg / 360.0, 1.0);
        if (cycle < 0.0) cycle += 1.0;
        double val = amp * (1.0 - 4.0 * std::abs(cycle - 0.5));
        outSamples[i] = val + offset;
    }
}

void Generators::generateSawtooth(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double freq = params.frequency;
    double phaseDeg = params.phase;
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double cycle = std::fmod(freq * t + phaseDeg / 360.0, 1.0);
        if (cycle < 0.0) cycle += 1.0;
        double val = amp * (2.0 * cycle - 1.0);
        outSamples[i] = val + offset;
    }
}

void Generators::generateChirp(const SignalParams& params, double* outSamples, int count) {
    double rate = params.sampleRate > 0 ? params.sampleRate : 1.0;
    double amp = params.amplitude;
    double fStart = params.chirpStartFreq;
    double fEnd = params.chirpEndFreq;
    double dur = (std::max)(0.001, params.duration);
    double sweepRate = (fEnd - fStart) / dur;
    double phaseRad = params.phase * (M_PI / 180.0);
    double offset = params.offset;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double instantaneousPhase = 2.0 * M_PI * (fStart * t + 0.5 * sweepRate * t * t) + phaseRad;
        outSamples[i] = amp * std::sin(instantaneousPhase) + offset;
    }
}

void Generators::generateGaussianNoise(const SignalParams& params, double* outSamples, int count) {
    double mean = params.gaussianMean;
    double stdDev = params.gaussianStdDev > 0 ? params.gaussianStdDev : params.amplitude;
    double offset = params.offset;
    std::random_device rd;
    std::mt19937 gen(rd());
    std::normal_distribution<double> dist(0.0, 1.0);

    for (int i = 0; i < count; ++i) {
        outSamples[i] = mean + stdDev * dist(gen) + offset;
    }
}

void Generators::generateRandom(const SignalParams& params, double* outSamples, int count) {
    double minVal = params.randomMin;
    double maxVal = params.randomMax;
    double range = maxVal - minVal;
    if (range <= 0.0) range = (params.amplitude > 0 ? params.amplitude : 1.0) * 2.0;
    double offset = params.offset;
    std::random_device rd;
    std::mt19937 gen(rd());
    std::uniform_real_distribution<double> dist(0.0, 1.0);

    for (int i = 0; i < count; ++i) {
        outSamples[i] = minVal + range * dist(gen) + offset;
    }
}

void Generators::applyWaveOption(double* samples, int count, WaveOption waveOption, double waveAmp, double waveFreq, double sampleRate, double duration) {
    if (!samples || count <= 0 || waveOption == WaveOption::None || waveAmp <= 0.0) return;

    double rate = sampleRate > 0 ? sampleRate : 100.0;
    double dur = duration > 0 ? duration : 10.0;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double waveVal = 0.0;
        switch (waveOption) {
            case WaveOption::Sine:
                waveVal = waveAmp * std::sin(2.0 * M_PI * waveFreq * t);
                break;
            case WaveOption::Cosine:
                waveVal = waveAmp * std::cos(2.0 * M_PI * waveFreq * t);
                break;
            case WaveOption::Square:
                waveVal = waveAmp * (std::sin(2.0 * M_PI * waveFreq * t) >= 0.0 ? 1.0 : -1.0);
                break;
            case WaveOption::Triangle:
                waveVal = waveAmp * (2.0 / M_PI * std::asin(std::sin(2.0 * M_PI * waveFreq * t)));
                break;
            case WaveOption::Sawtooth: {
                double phaseFrac = (waveFreq * t) - std::floor(waveFreq * t);
                waveVal = waveAmp * (2.0 * phaseFrac - 1.0);
                break;
            }
            case WaveOption::Chirp: {
                double sweep = (waveFreq * 4.0 - waveFreq) / (std::max)(0.1, dur);
                waveVal = waveAmp * std::sin(2.0 * M_PI * (waveFreq * t + 0.5 * sweep * t * t));
                break;
            }
            default:
                break;
        }
        samples[i] += waveVal;
    }
}

void Generators::applyNoiseOption(double* samples, int count, NoiseOption noiseOption, double noiseLevel) {
    if (!samples || count <= 0 || noiseOption == NoiseOption::None || noiseLevel <= 0.0) return;

    std::random_device rd;
    std::mt19937 gen(rd());
    std::normal_distribution<double> normalDist(0.0, 1.0);
    std::uniform_real_distribution<double> uniformDist(0.0, 1.0);

    double drift = 0.0;
    for (int i = 0; i < count; ++i) {
        double noiseVal = 0.0;
        switch (noiseOption) {
            case NoiseOption::Gaussian:
                noiseVal = normalDist(gen) * noiseLevel;
                break;
            case NoiseOption::Uniform:
                noiseVal = (uniformDist(gen) * 2.0 - 1.0) * noiseLevel;
                break;
            case NoiseOption::SensorDrift:
                drift = 0.85 * drift + normalDist(gen) * (noiseLevel * 0.5);
                noiseVal = drift + normalDist(gen) * (noiseLevel * 0.5);
                break;
            case NoiseOption::HighFrequency:
                noiseVal = ((i % 2 == 0 ? 1.0 : -1.0) * (0.5 + 0.5 * uniformDist(gen))) * noiseLevel;
                break;
            default:
                break;
        }
        samples[i] += noiseVal;
    }
}

} // namespace Astra
