#include <jni.h>
#if __has_include("../include/AstraEngine.h")
#include "../include/AstraEngine.h"
#include "../include/Generators.hpp"
#include "../include/FormulaEngine.hpp"
#include "../include/DspStatistics.hpp"
#else
#include "AstraEngine.h"
#include "Generators.hpp"
#include "FormulaEngine.hpp"
#include "DspStatistics.hpp"
#endif
#include <string>
#include <vector>
#include <memory>
#include <cmath>
#include <exception>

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

} // extern "C"



