#pragma once
#ifndef ASTRA_GENERATORS_HPP
#define ASTRA_GENERATORS_HPP

#include "AstraEngine.h"
#include <vector>

namespace Astra {

class Generators {
public:
    static void generate(const SignalParams& params, double* outSamples, int count);
    static void applyWaveOption(double* samples, int count, WaveOption waveOption, double waveAmp, double waveFreq, double sampleRate, double duration);
    static void applyNoiseOption(double* samples, int count, NoiseOption noiseOption, double noiseLevel);

private:
    static void generateStep(const SignalParams& params, double* outSamples, int count);
    static void generateRamp(const SignalParams& params, double* outSamples, int count);
    static void generateConstant(const SignalParams& params, double* outSamples, int count);
    static void generatePulse(const SignalParams& params, double* outSamples, int count);
    static void generateExponential(const SignalParams& params, double* outSamples, int count);
    static void generateSine(const SignalParams& params, double* outSamples, int count);
    static void generateSquare(const SignalParams& params, double* outSamples, int count);
    static void generateTriangle(const SignalParams& params, double* outSamples, int count);
    static void generateSawtooth(const SignalParams& params, double* outSamples, int count);
    static void generateChirp(const SignalParams& params, double* outSamples, int count);
    static void generateGaussianNoise(const SignalParams& params, double* outSamples, int count);
    static void generateRandom(const SignalParams& params, double* outSamples, int count);
};

} // namespace Astra

#endif // ASTRA_GENERATORS_HPP
