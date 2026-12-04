#pragma once
#ifndef ASTRA_ADC_DAC_ENGINE_H
#define ASTRA_ADC_DAC_ENGINE_H

#include "AstraEngine.h"
#include <cstdint>
#include <cstddef>
#include <vector>
#include <mutex>

namespace Astra {

/**
 * High-performance A2D (ADC) & D2A (DAC) conversion and compact 32-bit circular
 * ring-buffer engine.
 *
 * Uses compact float (float32, 4 bytes) for physical voltages and uint32_t
 * (uint32, 4 bytes) for raw digital quantization codes to bound RAM usage on
 * high-throughput acquisition streams.
 */
class AdcDacEngine {
public:
    static int clampBitDepth(int bitDepth);
    static uint64_t maxDigitalCode(int bitDepth);

    // Scalar conversions
    static uint32_t voltageToCode(float voltage, float vMin, float vMax, int bitDepth);
    static float codeToVoltage(uint32_t code, float vMin, float vMax, int bitDepth);

    // Batch array conversions (float32 <-> uint32)
    static void convertVoltageArrayToCodes(
        const float* voltages, uint32_t* outCodes, int count,
        float vMin, float vMax, int bitDepth);

    static void convertCodeArrayToVoltages(
        const uint32_t* codes, float* outVoltages, int count,
        float vMin, float vMax, int bitDepth);

    // Quantize analog float32 samples through ADC -> DAC reconstruction
    static void quantizeVoltageArray(
        const float* inVoltages, float* outQuantized, int count,
        float vMin, float vMax, int bitDepth);
};

/**
 * Fixed-capacity, thread-safe circular ring buffer holding paired float32
 * analog voltage samples and uint32 raw ADC/DAC codes in C++ RAM.
 */
class CircularSignalBuffer {
public:
    explicit CircularSignalBuffer(size_t capacity);

    void pushSample(float voltage, uint32_t code);
    void pushBatch(const float* voltages, const uint32_t* codes, int count);

    // Copies samples in chronological order (oldest -> newest). Returns copied count.
    int snapshotVoltages(float* outVoltages, int maxCount) const;
    int snapshotCodes(uint32_t* outCodes, int maxCount) const;

    void clear();
    size_t capacity() const;
    size_t size() const;
    uint64_t totalWritten() const;
    size_t memoryBytes() const;

private:
    size_t capacity_;
    std::vector<float> voltageRing_;
    std::vector<uint32_t> codeRing_;
    size_t writeHead_{0};
    size_t count_{0};
    uint64_t totalWritten_{0};
    mutable std::mutex mutex_;
};

} // namespace Astra

#endif // ASTRA_ADC_DAC_ENGINE_H
