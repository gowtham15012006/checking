#include <jni.h>
#if __has_include("../include/AstraEngine.h")
#include "../include/AstraEngine.h"
#include "../include/Generators.hpp"
#include "../include/FormulaEngine.hpp"
#include "../include/DspStatistics.hpp"
#include "../include/AdcDacEngine.hpp"
#else
#include "AstraEngine.h"
#include "Generators.hpp"
#include "FormulaEngine.hpp"
#include "DspStatistics.hpp"
#include "AdcDacEngine.hpp"
#endif
#include <string>
#include <vector>
#include <memory>
#include <cmath>
#include <exception>
#include <unordered_map>
#include <mutex>
#include <atomic>

namespace {
    std::mutex gRingMutex;
    std::unordered_map<jlong, std::shared_ptr<Astra::CircularSignalBuffer>> gRingBuffers;
    std::atomic<jlong> gNextRingHandle{1};

    std::shared_ptr<Astra::CircularSignalBuffer> findRingBuffer(jlong handle) {
        if (handle <= 0) return nullptr;
        std::lock_guard<std::mutex> lock(gRingMutex);
        auto it = gRingBuffers.find(handle);
        return (it != gRingBuffers.end()) ? it->second : nullptr;
    }
}

// Exported C-linkage JNI native method entry points conforming to Java Native Interface spec
extern "C" {

ASTRA_EXPORT jboolean JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeIsAvailable(
    JNIEnv* /*env*/, jclass /*clazz*/) {
    return JNI_TRUE;
}

ASTRA_EXPORT jdoubleArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeGenerateSignal(
    JNIEnv* env, jclass /*clazz*/,
    jint signalType,
    jdouble sampleRate,
    jdouble duration,
    jint totalSamples,
    jdouble amplitude,
    jdouble frequency,
    jdouble phase,
    jdouble offset,
    jdouble dutyCycle,
    jdouble stepInitial,
    jdouble stepFinal,
    jdouble stepTime,
    jdouble rampStart,
    jdouble rampEnd,
    jdouble rampDuration,
    jdouble pulseStart,
    jdouble pulseWidth,
    jdouble decayRate,
    jdouble chirpStartFreq,
    jdouble chirpEndFreq,
    jdouble gaussianMean,
    jdouble gaussianStdDev,
    jdouble randomMin,
    jdouble randomMax
) {
    if (totalSamples <= 0 || env == nullptr) {
        return env != nullptr ? env->NewDoubleArray(0) : nullptr;
    }

    try {
        Astra::SignalParams params;
        params.signalType = static_cast<Astra::SignalType>(signalType);
        params.sampleRate = sampleRate;
        params.duration = duration;
        params.totalSamples = totalSamples;
        params.amplitude = amplitude;
        params.frequency = frequency;
        params.phase = phase;
        params.offset = offset;
        params.dutyCycle = dutyCycle;
        params.stepInitial = stepInitial;
        params.stepFinal = stepFinal;
        params.stepTime = stepTime;
        params.rampStart = rampStart;
        params.rampEnd = rampEnd;
        params.rampDuration = rampDuration;
        params.pulseStart = pulseStart;
        params.pulseWidth = pulseWidth;
        params.decayRate = decayRate;
        params.chirpStartFreq = chirpStartFreq;
        params.chirpEndFreq = chirpEndFreq;
        params.gaussianMean = gaussianMean;
        params.gaussianStdDev = gaussianStdDev;
        params.randomMin = randomMin;
        params.randomMax = randomMax;

        std::vector<double> buffer(static_cast<std::size_t>(totalSamples));
        Astra::Generators::generate(params, buffer.data(), totalSamples);

        jdoubleArray result = env->NewDoubleArray(totalSamples);
        if (result != nullptr) {
            env->SetDoubleArrayRegion(result, 0, totalSamples, buffer.data());
        }
        return result;
    } catch (...) {
        return env->NewDoubleArray(0);
    }
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeApplyWaveOption(
    JNIEnv* env, jclass /*clazz*/,
    jdoubleArray samplesArray,
    jint waveOption,
    jdouble waveAmp,
    jdouble waveFreq,
    jdouble sampleRate,
    jdouble duration
) {
    if (env == nullptr || samplesArray == nullptr) return;
    jsize len = env->GetArrayLength(samplesArray);
    if (len <= 0) return;

    jdouble* elems = env->GetDoubleArrayElements(samplesArray, nullptr);
    if (elems == nullptr) return;

    try {
        Astra::Generators::applyWaveOption(
            elems,
            len,
            static_cast<Astra::WaveOption>(waveOption),
            waveAmp,
            waveFreq,
            sampleRate,
            duration
        );
        env->ReleaseDoubleArrayElements(samplesArray, elems, 0);
    } catch (...) {
        env->ReleaseDoubleArrayElements(samplesArray, elems, JNI_ABORT);
    }
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeApplyNoiseOption(
    JNIEnv* env, jclass /*clazz*/,
    jdoubleArray samplesArray,
    jint noiseOption,
    jdouble noiseLevel
) {
    if (env == nullptr || samplesArray == nullptr) return;
    jsize len = env->GetArrayLength(samplesArray);
    if (len <= 0) return;

    jdouble* elems = env->GetDoubleArrayElements(samplesArray, nullptr);
    if (elems == nullptr) return;

    try {
        Astra::Generators::applyNoiseOption(
            elems,
            len,
            static_cast<Astra::NoiseOption>(noiseOption),
            noiseLevel
        );
        env->ReleaseDoubleArrayElements(samplesArray, elems, 0);
    } catch (...) {
        env->ReleaseDoubleArrayElements(samplesArray, elems, JNI_ABORT);
    }
}

ASTRA_EXPORT jboolean JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeApplyFormula(
    JNIEnv* env, jclass /*clazz*/,
    jdoubleArray samplesArray,
    jstring formulaStr,
    jdouble sampleRate,
    jdouble amplitude,
    jdouble frequency,
    jdouble phaseRad,
    jdouble offset,
    jboolean additive
) {
    if (env == nullptr || samplesArray == nullptr || formulaStr == nullptr) return JNI_FALSE;
    jsize len = env->GetArrayLength(samplesArray);
    if (len <= 0) return JNI_FALSE;

    const char* chars = env->GetStringUTFChars(formulaStr, nullptr);
    if (chars == nullptr) return JNI_FALSE;
    std::string formula(chars);
    env->ReleaseStringUTFChars(formulaStr, chars);

    try {
        auto node = Astra::FormulaEngine::parse(formula);
        jdouble* elems = env->GetDoubleArrayElements(samplesArray, nullptr);
        if (elems == nullptr) return JNI_FALSE;

        Astra::FormulaEngine::evaluateBatch(
            *node,
            elems,
            len,
            sampleRate,
            amplitude,
            frequency,
            phaseRad,
            offset,
            additive == JNI_TRUE
        );

        env->ReleaseDoubleArrayElements(samplesArray, elems, 0);
        return JNI_TRUE;
    } catch (...) {
        return JNI_FALSE;
    }
}

ASTRA_EXPORT jstring JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeValidateFormula(
    JNIEnv* env, jclass /*clazz*/,
    jstring formulaStr
) {
    if (env == nullptr) return nullptr;
    if (formulaStr == nullptr) {
        return env->NewStringUTF("Expression cannot be empty.");
    }
    const char* chars = env->GetStringUTFChars(formulaStr, nullptr);
    if (chars == nullptr) return nullptr;
    std::string formula(chars);
    env->ReleaseStringUTFChars(formulaStr, chars);

    std::string error;
    if (Astra::FormulaEngine::validate(formula, error)) {
        return nullptr;
    }
    return env->NewStringUTF(error.c_str());
}

ASTRA_EXPORT jdoubleArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeCalculateStatistics(
    JNIEnv* env, jclass /*clazz*/,
    jdoubleArray samplesArray,
    jdouble sampleRate
) {
    if (env == nullptr || samplesArray == nullptr) {
        return env != nullptr ? env->NewDoubleArray(0) : nullptr;
    }
    jsize len = env->GetArrayLength(samplesArray);
    if (len <= 0) return env->NewDoubleArray(0);

    jdouble* elems = env->GetDoubleArrayElements(samplesArray, nullptr);
    if (elems == nullptr) return env->NewDoubleArray(0);

    try {
        Astra::SignalMetrics metrics = Astra::DspStatistics::calculate(elems, len, sampleRate);
        env->ReleaseDoubleArrayElements(samplesArray, elems, JNI_ABORT);

        // Array order: [min, max, mean, rms, stdDev, peakToPeak, sampleCount, durationSec, sampleRate, peak, crestFactor]
        const jdouble results[11] = {
            metrics.min,
            metrics.max,
            metrics.mean,
            metrics.rms,
            metrics.stdDev,
            metrics.peakToPeak,
            static_cast<double>(metrics.sampleCount),
            metrics.durationSec,
            metrics.sampleRate,
            metrics.peak,
            metrics.crestFactor
        };

        jdoubleArray outArr = env->NewDoubleArray(11);
        if (outArr != nullptr) {
            env->SetDoubleArrayRegion(outArr, 0, 11, results);
        }
        return outArr;
    } catch (...) {
        env->ReleaseDoubleArrayElements(samplesArray, elems, JNI_ABORT);
        return env->NewDoubleArray(0);
    }
}

ASTRA_EXPORT jdouble JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeSimSensorStep(
    JNIEnv* /*env*/, jclass /*clazz*/,
    jdouble currentTemp,
    jdouble ambientTemp,
    jdouble heatWatts,
    jdouble rth,
    jdouble cth,
    jdouble dt,
    jboolean fanActive,
    jboolean throttled
) {
    double effHeat = throttled ? (heatWatts * 0.70) : heatWatts;
    double effRth = fanActive ? (rth * 0.20) : rth;
    double fanAirflowWatts = fanActive ? 15.0 : 0.0;
    double dissipation = ((currentTemp - ambientTemp) / (effRth > 0.001 ? effRth : 0.001)) + fanAirflowWatts;
    double net = effHeat - dissipation;
    double delta = (net / (cth > 0.001 ? cth : 1.0)) * dt;
    return currentTemp + delta;
}

// ============================================================================
// Phase 1: A2D (ADC) / D2A (DAC) & Compact float32/uint32 Ring Buffer JNI
// ============================================================================

ASTRA_EXPORT jint JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeVoltageToCode(
    JNIEnv* /*env*/, jclass /*clazz*/,
    jfloat voltage, jfloat vMin, jfloat vMax, jint bitDepth
) {
    uint32_t code = Astra::AdcDacEngine::voltageToCode(voltage, vMin, vMax, bitDepth);
    return static_cast<jint>(code);
}

ASTRA_EXPORT jfloat JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeCodeToVoltage(
    JNIEnv* /*env*/, jclass /*clazz*/,
    jint code, jfloat vMin, jfloat vMax, jint bitDepth
) {
    return Astra::AdcDacEngine::codeToVoltage(static_cast<uint32_t>(code), vMin, vMax, bitDepth);
}

ASTRA_EXPORT jintArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeConvertVoltagesToCodes(
    JNIEnv* env, jclass /*clazz*/,
    jfloatArray voltagesArray, jfloat vMin, jfloat vMax, jint bitDepth
) {
    if (env == nullptr || voltagesArray == nullptr) {
        return env != nullptr ? env->NewIntArray(0) : nullptr;
    }
    jsize len = env->GetArrayLength(voltagesArray);
    if (len <= 0) return env->NewIntArray(0);

    jfloat* inElems = env->GetFloatArrayElements(voltagesArray, nullptr);
    if (inElems == nullptr) return env->NewIntArray(0);

    std::vector<uint32_t> codes(static_cast<size_t>(len), 0U);
    Astra::AdcDacEngine::convertVoltageArrayToCodes(inElems, codes.data(), len, vMin, vMax, bitDepth);
    env->ReleaseFloatArrayElements(voltagesArray, inElems, JNI_ABORT);

    jintArray outArr = env->NewIntArray(len);
    if (outArr != nullptr) {
        env->SetIntArrayRegion(outArr, 0, len, reinterpret_cast<const jint*>(codes.data()));
    }
    return outArr;
}

ASTRA_EXPORT jfloatArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeConvertCodesToVoltages(
    JNIEnv* env, jclass /*clazz*/,
    jintArray codesArray, jfloat vMin, jfloat vMax, jint bitDepth
) {
    if (env == nullptr || codesArray == nullptr) {
        return env != nullptr ? env->NewFloatArray(0) : nullptr;
    }
    jsize len = env->GetArrayLength(codesArray);
    if (len <= 0) return env->NewFloatArray(0);

    jint* inElems = env->GetIntArrayElements(codesArray, nullptr);
    if (inElems == nullptr) return env->NewFloatArray(0);

    std::vector<float> voltages(static_cast<size_t>(len), 0.0f);
    Astra::AdcDacEngine::convertCodeArrayToVoltages(
        reinterpret_cast<const uint32_t*>(inElems), voltages.data(), len, vMin, vMax, bitDepth);
    env->ReleaseIntArrayElements(codesArray, inElems, JNI_ABORT);

    jfloatArray outArr = env->NewFloatArray(len);
    if (outArr != nullptr) {
        env->SetFloatArrayRegion(outArr, 0, len, voltages.data());
    }
    return outArr;
}

ASTRA_EXPORT jfloatArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeQuantizeVoltages(
    JNIEnv* env, jclass /*clazz*/,
    jfloatArray voltagesArray, jfloat vMin, jfloat vMax, jint bitDepth
) {
    if (env == nullptr || voltagesArray == nullptr) {
        return env != nullptr ? env->NewFloatArray(0) : nullptr;
    }
    jsize len = env->GetArrayLength(voltagesArray);
    if (len <= 0) return env->NewFloatArray(0);

    jfloat* inElems = env->GetFloatArrayElements(voltagesArray, nullptr);
    if (inElems == nullptr) return env->NewFloatArray(0);

    std::vector<float> quantized(static_cast<size_t>(len), 0.0f);
    Astra::AdcDacEngine::quantizeVoltageArray(inElems, quantized.data(), len, vMin, vMax, bitDepth);
    env->ReleaseFloatArrayElements(voltagesArray, inElems, JNI_ABORT);

    jfloatArray outArr = env->NewFloatArray(len);
    if (outArr != nullptr) {
        env->SetFloatArrayRegion(outArr, 0, len, quantized.data());
    }
    return outArr;
}

ASTRA_EXPORT jlong JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeCreateRingBuffer(
    JNIEnv* /*env*/, jclass /*clazz*/, jint capacity
) {
    size_t cap = (capacity > 0) ? static_cast<size_t>(capacity) : 1024;
    auto buf = std::make_shared<Astra::CircularSignalBuffer>(cap);
    jlong handle = gNextRingHandle.fetch_add(1);
    std::lock_guard<std::mutex> lock(gRingMutex);
    gRingBuffers[handle] = std::move(buf);
    return handle;
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeDestroyRingBuffer(
    JNIEnv* /*env*/, jclass /*clazz*/, jlong handle
) {
    if (handle <= 0) return;
    std::lock_guard<std::mutex> lock(gRingMutex);
    gRingBuffers.erase(handle);
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingPushSample(
    JNIEnv* /*env*/, jclass /*clazz*/, jlong handle, jfloat voltage, jint code
) {
    auto buf = findRingBuffer(handle);
    if (buf) {
        buf->pushSample(voltage, static_cast<uint32_t>(code));
    }
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingPushBatch(
    JNIEnv* env, jclass /*clazz*/, jlong handle, jfloatArray voltagesArray, jintArray codesArray
) {
    auto buf = findRingBuffer(handle);
    if (!buf || env == nullptr) return;

    jsize vLen = (voltagesArray != nullptr) ? env->GetArrayLength(voltagesArray) : 0;
    jsize cLen = (codesArray != nullptr) ? env->GetArrayLength(codesArray) : 0;
    jsize count = (vLen > 0 && cLen > 0) ? std::min(vLen, cLen) : std::max(vLen, cLen);
    if (count <= 0) return;

    jfloat* vPtr = (voltagesArray != nullptr && vLen > 0) ? env->GetFloatArrayElements(voltagesArray, nullptr) : nullptr;
    jint* cPtr = (codesArray != nullptr && cLen > 0) ? env->GetIntArrayElements(codesArray, nullptr) : nullptr;

    buf->pushBatch(vPtr, reinterpret_cast<const uint32_t*>(cPtr), count);

    if (vPtr) env->ReleaseFloatArrayElements(voltagesArray, vPtr, JNI_ABORT);
    if (cPtr) env->ReleaseIntArrayElements(codesArray, cPtr, JNI_ABORT);
}

ASTRA_EXPORT jfloatArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingSnapshotVoltages(
    JNIEnv* env, jclass /*clazz*/, jlong handle, jint maxCount
) {
    if (env == nullptr) return nullptr;
    auto buf = findRingBuffer(handle);
    if (!buf || maxCount <= 0) return env->NewFloatArray(0);

    std::vector<float> tmp(static_cast<size_t>(maxCount));
    int copied = buf->snapshotVoltages(tmp.data(), maxCount);
    jfloatArray outArr = env->NewFloatArray(copied);
    if (outArr != nullptr && copied > 0) {
        env->SetFloatArrayRegion(outArr, 0, copied, tmp.data());
    }
    return outArr;
}

ASTRA_EXPORT jintArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingSnapshotCodes(
    JNIEnv* env, jclass /*clazz*/, jlong handle, jint maxCount
) {
    if (env == nullptr) return nullptr;
    auto buf = findRingBuffer(handle);
    if (!buf || maxCount <= 0) return env->NewIntArray(0);

    std::vector<uint32_t> tmp(static_cast<size_t>(maxCount));
    int copied = buf->snapshotCodes(tmp.data(), maxCount);
    jintArray outArr = env->NewIntArray(copied);
    if (outArr != nullptr && copied > 0) {
        env->SetIntArrayRegion(outArr, 0, copied, reinterpret_cast<const jint*>(tmp.data()));
    }
    return outArr;
}

ASTRA_EXPORT jlongArray JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingGetInfo(
    JNIEnv* env, jclass /*clazz*/, jlong handle
) {
    if (env == nullptr) return nullptr;
    jlong info[4] = {0, 0, 0, 0};
    auto buf = findRingBuffer(handle);
    if (buf) {
        info[0] = static_cast<jlong>(buf->size());
        info[1] = static_cast<jlong>(buf->capacity());
        info[2] = static_cast<jlong>(buf->totalWritten());
        info[3] = static_cast<jlong>(buf->memoryBytes());
    }
    jlongArray outArr = env->NewLongArray(4);
    if (outArr != nullptr) {
        env->SetLongArrayRegion(outArr, 0, 4, info);
    }
    return outArr;
}

ASTRA_EXPORT void JNICALL Java_ui_editor_signalTab_nativebridge_NativeSignalBridge_nativeRingClear(
    JNIEnv* /*env*/, jclass /*clazz*/, jlong handle
) {
    auto buf = findRingBuffer(handle);
    if (buf) {
        buf->clear();
    }
}

} // extern "C"



