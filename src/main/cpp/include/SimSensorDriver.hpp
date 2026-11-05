#pragma once

#include "SensorDriver.hpp"
#include <cmath>
#include <random>
#include <chrono>
#include <thread>
#include <atomic>
#include <string>

namespace Astra::Drivers {

/**
 * SimSensor: Simulated Temperature Sensor Driver.
 * Based on Microsoft's Windows Driver Samples (thermal/simsensor).
 *
 * Implements a thermal zone model calculating temperature evolution using
 * heat dissipation, thermal inertia, ambient fluctuation, and active/passive trip points.
 * Operates in Celsius (°C) and standard ACPI tenths of Kelvin (deci-Kelvin).
 */
class SimSensorDriver : public ISensorDriver {
public:
    struct ThermalZoneConfig {
        double ambientTempC = 25.0;       // Ambient reference temperature (°C)
        double heatLoadWatts = 15.0;      // Simulated heat source (Watts)
        double thermalResistance = 2.2;   // Thermal resistance Rth (°C/W)
        double thermalCapacity = 45.0;    // Thermal capacity Cth (J/°C)
        double passiveTripPointC = 60.0;  // Passive cooling throttle trip point (°C)
        double activeTripPointC = 75.0;   // Active cooling (fan) trip point (°C)
        double criticalTripPointC = 95.0; // Critical shutdown threshold (°C)
        double noiseStdDev = 0.08;        // Sensor measurement noise standard deviation (°C)
        double sampleRateHz = 10.0;       // Polling / acquisition sample rate
    };

    SimSensorDriver() : config_() {}
    explicit SimSensorDriver(const ThermalZoneConfig& config) : config_(config) {}
    ~SimSensorDriver() override { stopAcquisition(); }

    bool initialize() override {
        currentTempC_ = config_.ambientTempC;
        fanActive_ = false;
        throttled_ = false;
        initialized_ = true;
        return true;
    }

    bool startAcquisition(SensorCallback callback) override {
        if (!initialized_ && !initialize()) return false;
        if (acquiring_.exchange(true)) return true;

        callback_ = callback;
        workerThread_ = std::thread(&SimSensorDriver::acquisitionLoop, this);
        return true;
    }

    void stopAcquisition() override {
        if (!acquiring_.exchange(false)) return;
        if (workerThread_.joinable()) {
            workerThread_.join();
        }
    }

    bool isAcquiring() const override {
        return acquiring_.load();
    }

    std::string getDeviceName() const override {
        return "SimSensor (Windows Thermal Sample Driver Model)";
    }

    // Step thermal simulation by dt seconds and return current noisy temperature (°C)
    double step(double dtSeconds) {
        if (dtSeconds <= 0.0) dtSeconds = 0.01;

        // Determine cooling state based on ACPI thermal trip points
        if (currentTempC_ >= config_.activeTripPointC) {
            fanActive_ = true;
        } else if (currentTempC_ < config_.activeTripPointC - 5.0) {
            fanActive_ = false;
        }

        if (currentTempC_ >= config_.passiveTripPointC) {
            throttled_ = true;
        } else if (currentTempC_ < config_.passiveTripPointC - 3.0) {
            throttled_ = false;
        }

        // Active cooling drops thermal resistance; throttling drops heat load
        double effectiveHeat = throttled_ ? (config_.heatLoadWatts * 0.70) : config_.heatLoadWatts;
        double effectiveRth = fanActive_ ? (config_.thermalResistance * 0.20) : config_.thermalResistance;
        double fanAirflowWatts = fanActive_ ? 15.0 : 0.0;

        // Differential equation: dT/dt = (Q - (T - Tamb)/Rth - Qfan) / Cth
        double heatDissipation = ((currentTempC_ - config_.ambientTempC) / effectiveRth) + fanAirflowWatts;
        double netHeat = effectiveHeat - heatDissipation;
        double dTemp = (netHeat / config_.thermalCapacity) * dtSeconds;
        currentTempC_ += dTemp;

        // Clamp within realistic thermal boundary [-40°C, 150°C]
        if (currentTempC_ < -40.0) currentTempC_ = -40.0;
        if (currentTempC_ > 150.0) currentTempC_ = 150.0;

        // Add ADC sensor noise
        double noise = normalDist_(randomEngine_) * config_.noiseStdDev;
        return currentTempC_ + noise;
    }

    // Convert temperature to ACPI standard tenths of Kelvin (deci-Kelvin, e.g. 2981 = 25.0°C)
    static uint32_t toDeciKelvin(double tempC) {
        double kelvin = tempC + 273.15;
        if (kelvin < 0.0) kelvin = 0.0;
        return static_cast<uint32_t>(std::round(kelvin * 10.0));
    }

    // Convert ACPI tenths of Kelvin back to Celsius
    static double fromDeciKelvin(uint32_t deciKelvin) {
        return (static_cast<double>(deciKelvin) / 10.0) - 273.15;
    }

    double getCurrentTempC() const { return currentTempC_; }
    bool isFanActive() const { return fanActive_; }
    bool isThrottled() const { return throttled_; }
    void setHeatLoadWatts(double watts) { config_.heatLoadWatts = watts; }
    void setAmbientTempC(double ambientC) { config_.ambientTempC = ambientC; }
    ThermalZoneConfig& getConfig() { return config_; }

private:
    void acquisitionLoop() {
        auto interval = std::chrono::microseconds(static_cast<int64_t>(1000000.0 / config_.sampleRateHz));
        double dt = 1.0 / config_.sampleRateHz;

        while (acquiring_.load()) {
            double sample = step(dt);

            if (callback_) {
                SensorSampleBatch batch;
                batch.sensorId = "SIM-TEMP-001";
                batch.sensorName = "SimSensor Thermal Zone";
                batch.type = SensorType::ARTIFICIAL_GENERATOR;
                batch.sampleRate = config_.sampleRateHz;
                batch.unit = "°C";
                batch.samples.push_back(sample);
                batch.timestampNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
                    std::chrono::system_clock::now().time_since_epoch()).count();

                callback_(batch);
            }

            std::this_thread::sleep_for(interval);
        }
    }

    ThermalZoneConfig config_;
    double currentTempC_ = 25.0;
    bool fanActive_ = false;
    bool throttled_ = false;
    bool initialized_ = false;
    std::atomic<bool> acquiring_{false};
    SensorCallback callback_;
    std::thread workerThread_;

    std::default_random_engine randomEngine_{42};
    std::normal_distribution<double> normalDist_{0.0, 1.0};
};

} // namespace Astra::Drivers
