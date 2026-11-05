#pragma once

#include <string>
#include <vector>
#include <cstdint>

struct SignalRecord {
    std::string path;
    std::string name;
    std::string type;
    std::string device;
    std::string unit;
    double sampleRate = 0.0;
    std::string timestamp;
    std::vector<double> samples;
};

/**
 * Pure C++ HDF5 Reader & Inspector for Sensor and Actuator streams.
 */
class Hdf5SignalReader {
public:
    static bool readSignal(const std::string& filePath, const std::string& datasetPath, SignalRecord& outRecord);
    static bool readSignalSlice(const std::string& filePath, const std::string& datasetPath,
                                size_t offset, size_t count, std::vector<double>& outSamples);
    static std::string inspectFileHierarchy(const std::string& filePath);
};
