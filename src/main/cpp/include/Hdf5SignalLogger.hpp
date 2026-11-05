#pragma once

#include <string>
#include <vector>
#include <unordered_map>
#include <mutex>
#include <cstdint>

// Forward declarations or HDF5 types
typedef int64_t hid_t;
typedef uint64_t hsize_t;

struct SignalMetadata {
    std::string signalName;
    std::string signalType;     // e.g. "Sine Wave", "ADC Voltage", "PWM"
    std::string deviceName;     // e.g. "Touchpad", "COM3", "Virtual"
    std::string unit;           // e.g. "V", "Hz", "deg", "mm"
    double sampleRate = 1.0;    // in Hz
    std::string creationTime;   // ISO timestamp
};

struct StreamHandle {
    hid_t datasetId = -1;
    hsize_t currentLength = 0;
    hsize_t chunkSize = 1024;
};

/**
 * High-performance C++ HDF5 Continuous Logger.
 * Handles extensible chunked datasets, automatic group hierarchy creation,
 * metadata attribute serialization, and thread-safe streaming.
 */
class Hdf5SignalLogger {
private:
    hid_t fileId = -1;
    std::string filePath;
    std::unordered_map<std::string, StreamHandle> activeStreams;
    std::mutex hdf5Mutex;

    hid_t getOrCreateGroup(const std::string& groupPath);
    void writeAttributeString(hid_t targetId, const std::string& attrName, const std::string& value);
    void writeAttributeDouble(hid_t targetId, const std::string& attrName, double value);

public:
    Hdf5SignalLogger();
    ~Hdf5SignalLogger();

    bool openFile(const std::string& path);
    bool registerStream(const std::string& fullPath, const SignalMetadata& meta, hsize_t chunkSize = 1024);
    bool appendData(const std::string& fullPath, const double* data, size_t count);
    bool appendData(const std::string& fullPath, const std::vector<double>& data);
    bool isFileOpen() const;
    void closeFile();
};
