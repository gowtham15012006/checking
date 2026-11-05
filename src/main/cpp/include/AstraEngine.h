#pragma once
#ifndef ASTRA_ENGINE_H
#define ASTRA_ENGINE_H

#ifdef _WIN32
    #define ASTRA_EXPORT __declspec(dllexport)
#else
    #define ASTRA_EXPORT __attribute__((visibility("default")))
#endif

#include <cstddef>
#include <cstdint>

namespace Astra {

// Signal Types matching Java SignalType enum ordinal
enum class SignalType : int {
    Step = 0,
    Ramp = 1,
    Constant = 2,
    Pulse = 3,
    Exponential = 4,
    Sine = 5,
    Square = 6,
    Chirp = 7,
    Triangle = 8,
    Sawtooth = 9,
    GaussianNoise = 10,
    Random = 11
};

// Wave Options matching Java WaveOption enum ordinal
enum class WaveOption : int {
    None = 0,
    Sine = 1,
    Square = 2,
    Triangle = 3,
    Sawtooth = 4,
    Cosine = 5,
    Chirp = 6
};

// Noise Options matching Java NoiseOption enum ordinal
enum class NoiseOption : int {
    None = 0,
    Gaussian = 1,
    Uniform = 2,
    SensorDrift = 3,
    HighFrequency = 4
};

// Signal generation parameters structure in C++
struct SignalParams {
    SignalType signalType{SignalType::Step};
    double sampleRate{1000.0};
    double duration{1.0};
    int totalSamples{1000};
    double amplitude{1.0};
    double frequency{1.0};
    double phase{0.0}; // in degrees
    double offset{0.0};
    double dutyCycle{0.5};
    double stepInitial{0.0};
    double stepFinal{1.0};
    double stepTime{0.5};
    double rampStart{0.0};
    double rampEnd{1.0};
    double rampDuration{1.0};
    double pulseStart{0.2};
    double pulseWidth{0.2};
    double decayRate{1.0};
    double chirpStartFreq{1.0};
    double chirpEndFreq{10.0};
    double gaussianMean{0.0};
    double gaussianStdDev{1.0};
    double randomMin{-1.0};
    double randomMax{1.0};
};

// Signal statistics summary structure in C++
struct SignalMetrics {
    double min{0.0};
    double max{0.0};
    double mean{0.0};
    double rms{0.0};
    double stdDev{0.0};
    double peakToPeak{0.0};
    double peak{0.0};
    double crestFactor{1.0};
    int sampleCount{0};
    double durationSec{0.0};
    double sampleRate{1.0};
};

} // namespace Astra

#endif // ASTRA_ENGINE_H
