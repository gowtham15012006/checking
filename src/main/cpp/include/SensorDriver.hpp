#pragma once

#include <string>
#include <vector>
#include <functional>

namespace Astra::Drivers {

enum class SensorType {
    REAL_TOUCHPAD,
    REAL_SERIAL_ADC,
    REAL_AUDIO_MIC,
    SIMULATED_THERMAL_ZONE,
    ARTIFICIAL_GENERATOR
};

struct SensorSampleBatch {
    std::string sensorId;
    std::string sensorName;
    SensorType type;
    double sampleRate;
    std::string unit;
    std::vector<double> samples;
    uint64_t timestampNs;
};

using SensorCallback = std::function<void(const SensorSampleBatch&)>;

class ISensorDriver {
public:
    virtual ~ISensorDriver() = default;
    virtual bool initialize() = 0;
    virtual bool startAcquisition(SensorCallback callback) = 0;
    virtual void stopAcquisition() = 0;
    virtual bool isAcquiring() const = 0;
    virtual std::string getDeviceName() const = 0;
};

} // namespace Astra::Drivers
