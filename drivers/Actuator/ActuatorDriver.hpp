#pragma once

#include <string>
#include <vector>
#include <cstdint>

namespace Astra::Drivers {

enum class ActuatorType {
    REAL_SPEAKER_DAC,
    REAL_SERIAL_SERVO,
    REAL_GPIO_PWM,
    ARTIFICIAL_VIRTUAL_SINK
};

struct ActuatorCommand {
    std::string actuatorId;
    ActuatorType type;
    double sampleRate;
    std::string unit;
    std::vector<double> commandValues;
    uint64_t timestampNs;
};

class IActuatorDriver {
public:
    virtual ~IActuatorDriver() = default;
    virtual bool initialize() = 0;
    virtual bool sendCommand(const ActuatorCommand& cmd) = 0;
    virtual void stop() = 0;
    virtual std::string getDeviceName() const = 0;
};

} // namespace Astra::Drivers
