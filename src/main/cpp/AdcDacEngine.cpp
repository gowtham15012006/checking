#if __has_include("../include/AdcDacEngine.hpp")
#include "../include/AdcDacEngine.hpp"
#else
#include "AdcDacEngine.hpp"
#endif

#include <algorithm>
#include <cmath>

namespace Astra {

int AdcDacEngine::clampBitDepth(int bitDepth) {
    if (bitDepth < 1) return 1;
    if (bitDepth > 32) return 32;
    return bitDepth;
}

uint64_t AdcDacEngine::maxDigitalCode(int bitDepth) {
    int bits = clampBitDepth(bitDepth);
    if (bits == 32) {
        return 0xFFFFFFFFULL;
    }
    return (1ULL << bits) - 1ULL;
}

uint32_t AdcDacEngine::voltageToCode(float voltage, float vMin, float vMax, int bitDepth) {
    double span = static_cast<double>(vMax) - static_cast<double>(vMin);
    if (span <= 0.0 || std::isnan(voltage) || std::isnan(vMin) || std::isnan(vMax)) {
        return 0U;
    }

    double norm = (static_cast<double>(voltage) - static_cast<double>(vMin)) / span;
    if (norm <= 0.0) return 0U;

    uint64_t maxCode = maxDigitalCode(bitDepth);
    if (norm >= 1.0) return static_cast<uint32_t>(maxCode);

    double scaled = norm * static_cast<double>(maxCode);
    long long rounded = std::llround(scaled);
    if (rounded <= 0) return 0U;
    uint64_t clamped = static_cast<uint64_t>(rounded);
    if (clamped > maxCode) clamped = maxCode;
    return static_cast<uint32_t>(clamped);
}

float AdcDacEngine::codeToVoltage(uint32_t code, float vMin, float vMax, int bitDepth) {
    double span = static_cast<double>(vMax) - static_cast<double>(vMin);
    if (span <= 0.0 || std::isnan(vMin) || std::isnan(vMax)) {
        return vMin;
    }

    uint64_t maxCode = maxDigitalCode(bitDepth);
    if (maxCode == 0ULL) return vMin;

    uint64_t clampedCode = std::min<uint64_t>(static_cast<uint64_t>(code), maxCode);
    double ratio = static_cast<double>(clampedCode) / static_cast<double>(maxCode);
    double vOut = static_cast<double>(vMin) + (ratio * span);
    return static_cast<float>(vOut);
}

void AdcDacEngine::convertVoltageArrayToCodes(
    const float* voltages, uint32_t* outCodes, int count,
    float vMin, float vMax, int bitDepth
) {
    if (!voltages || !outCodes || count <= 0) return;

    double span = static_cast<double>(vMax) - static_cast<double>(vMin);
    if (span <= 0.0 || std::isnan(vMin) || std::isnan(vMax)) {
        std::fill(outCodes, outCodes + count, 0U);
        return;
    }

    uint64_t maxCode = maxDigitalCode(bitDepth);
    double invSpan = 1.0 / span;
    double maxCodeD = static_cast<double>(maxCode);

    for (int i = 0; i < count; ++i) {
        double v = static_cast<double>(voltages[i]);
        if (std::isnan(v)) {
            outCodes[i] = 0U;
            continue;
        }
        double norm = (v - static_cast<double>(vMin)) * invSpan;
        if (norm <= 0.0) {
            outCodes[i] = 0U;
        } else if (norm >= 1.0) {
            outCodes[i] = static_cast<uint32_t>(maxCode);
        } else {
            long long r = std::llround(norm * maxCodeD);
            uint64_t c = (r <= 0) ? 0ULL : static_cast<uint64_t>(r);
            if (c > maxCode) c = maxCode;
            outCodes[i] = static_cast<uint32_t>(c);
        }
    }
}

void AdcDacEngine::convertCodeArrayToVoltages(
    const uint32_t* codes, float* outVoltages, int count,
    float vMin, float vMax, int bitDepth
) {
    if (!codes || !outVoltages || count <= 0) return;

    double span = static_cast<double>(vMax) - static_cast<double>(vMin);
    if (span <= 0.0 || std::isnan(vMin) || std::isnan(vMax)) {
        std::fill(outVoltages, outVoltages + count, vMin);
        return;
    }

    uint64_t maxCode = maxDigitalCode(bitDepth);
    double scale = span / static_cast<double>(maxCode);
    double base = static_cast<double>(vMin);

    for (int i = 0; i < count; ++i) {
        uint64_t c = std::min<uint64_t>(static_cast<uint64_t>(codes[i]), maxCode);
        outVoltages[i] = static_cast<float>(base + static_cast<double>(c) * scale);
    }
}

void AdcDacEngine::quantizeVoltageArray(
    const float* inVoltages, float* outQuantized, int count,
    float vMin, float vMax, int bitDepth
) {
    if (!inVoltages || !outQuantized || count <= 0) return;

    double span = static_cast<double>(vMax) - static_cast<double>(vMin);
    if (span <= 0.0 || std::isnan(vMin) || std::isnan(vMax)) {
        std::fill(outQuantized, outQuantized + count, vMin);
        return;
    }

    uint64_t maxCode = maxDigitalCode(bitDepth);
    double invSpan = 1.0 / span;
    double maxCodeD = static_cast<double>(maxCode);
    double scale = span / maxCodeD;
    double base = static_cast<double>(vMin);

    for (int i = 0; i < count; ++i) {
        double v = static_cast<double>(inVoltages[i]);
        if (std::isnan(v)) {
            outQuantized[i] = vMin;
            continue;
        }
        double norm = (v - base) * invSpan;
        uint64_t c;
        if (norm <= 0.0) {
            c = 0ULL;
        } else if (norm >= 1.0) {
            c = maxCode;
        } else {
            long long r = std::llround(norm * maxCodeD);
            c = (r <= 0) ? 0ULL : static_cast<uint64_t>(r);
            if (c > maxCode) c = maxCode;
        }
        outQuantized[i] = static_cast<float>(base + static_cast<double>(c) * scale);
    }
}

// ============================================================================
// CircularSignalBuffer
// ============================================================================

CircularSignalBuffer::CircularSignalBuffer(size_t capacity)
    : capacity_(capacity < 16 ? 16 : capacity),
      voltageRing_(capacity_, 0.0f),
      codeRing_(capacity_, 0U) {
}

void CircularSignalBuffer::pushSample(float voltage, uint32_t code) {
    std::lock_guard<std::mutex> lock(mutex_);
    voltageRing_[writeHead_] = voltage;
    codeRing_[writeHead_] = code;
    writeHead_ = (writeHead_ + 1) % capacity_;
    if (count_ < capacity_) {
        ++count_;
    }
    ++totalWritten_;
}

void CircularSignalBuffer::pushBatch(const float* voltages, const uint32_t* codes, int count) {
    if ((!voltages && !codes) || count <= 0) return;
    std::lock_guard<std::mutex> lock(mutex_);
    for (int i = 0; i < count; ++i) {
        voltageRing_[writeHead_] = voltages ? voltages[i] : 0.0f;
        codeRing_[writeHead_] = codes ? codes[i] : 0U;
        writeHead_ = (writeHead_ + 1) % capacity_;
        if (count_ < capacity_) {
            ++count_;
        }
        ++totalWritten_;
    }
}

int CircularSignalBuffer::snapshotVoltages(float* outVoltages, int maxCount) const {
    if (!outVoltages || maxCount <= 0) return 0;
    std::lock_guard<std::mutex> lock(mutex_);
    size_t toCopy = std::min(count_, static_cast<size_t>(maxCount));
    size_t start = (count_ == capacity_) ? writeHead_ : 0;
    // If maxCount < count_, return the newest maxCount samples in chronological order
    if (toCopy < count_) {
        start = (start + (count_ - toCopy)) % capacity_;
    }
    for (size_t i = 0; i < toCopy; ++i) {
        outVoltages[i] = voltageRing_[(start + i) % capacity_];
    }
    return static_cast<int>(toCopy);
}

int CircularSignalBuffer::snapshotCodes(uint32_t* outCodes, int maxCount) const {
    if (!outCodes || maxCount <= 0) return 0;
    std::lock_guard<std::mutex> lock(mutex_);
    size_t toCopy = std::min(count_, static_cast<size_t>(maxCount));
    size_t start = (count_ == capacity_) ? writeHead_ : 0;
    if (toCopy < count_) {
        start = (start + (count_ - toCopy)) % capacity_;
    }
    for (size_t i = 0; i < toCopy; ++i) {
        outCodes[i] = codeRing_[(start + i) % capacity_];
    }
    return static_cast<int>(toCopy);
}

void CircularSignalBuffer::clear() {
    std::lock_guard<std::mutex> lock(mutex_);
    writeHead_ = 0;
    count_ = 0;
    totalWritten_ = 0;
}

size_t CircularSignalBuffer::capacity() const {
    return capacity_;
}

size_t CircularSignalBuffer::size() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return count_;
}

uint64_t CircularSignalBuffer::totalWritten() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return totalWritten_;
}

size_t CircularSignalBuffer::memoryBytes() const {
    return capacity_ * (sizeof(float) + sizeof(uint32_t));
}

} // namespace Astra
