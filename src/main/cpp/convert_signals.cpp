#include <iostream>
#include <fstream>
#include <sstream>
#include <vector>
#include <string>
#include <algorithm>
#if __has_include("hdf5.h")
#include "hdf5.h"
#elif __has_include(<hdf5.h>)
#include <hdf5.h>
#else
// Fallback definitions when system HDF5 C headers are not in the include path
typedef int64_t hid_t;
typedef uint64_t hsize_t;
typedef int htri_t;
#define H5F_ACC_TRUNC 0x0002u
#define H5P_DEFAULT 0
#define H5S_SCALAR 0
#define H5S_ALL 0
#define H5T_C_S1 0
#define H5T_STR_NULLTERM 0
#define H5T_NATIVE_DOUBLE 0
#endif

// Helper function to trim whitespace
static std::string trim(const std::string& str) {
    size_t first = str.find_first_not_of(" \t\r\n");
    if (first == std::string::npos) return "";
    size_t last = str.find_last_not_of(" \t\r\n");
    return str.substr(first, (last - first + 1));
}

// Helper to write string attributes in HDF5
static void writeStringAttr(hid_t loc_id, const std::string& attrName, const std::string& value) {
    hid_t str_type = H5Tcopy(H5T_C_S1);
    H5Tset_size(str_type, value.size() + 1);
    H5Tset_strpad(str_type, H5T_STR_NULLTERM);
    hid_t attr_space = H5Screate(H5S_SCALAR);
    hid_t attr_id = H5Acreate2(loc_id, attrName.c_str(), str_type, attr_space, H5P_DEFAULT, H5P_DEFAULT);
    H5Awrite(attr_id, str_type, value.c_str());
    H5Aclose(attr_id);
    H5Sclose(attr_space);
    H5Tclose(str_type);
}

// Helper to write double attributes in HDF5
static void writeDoubleAttr(hid_t loc_id, const std::string& attrName, double value) {
    hid_t attr_space = H5Screate(H5S_SCALAR);
    hid_t attr_id = H5Acreate2(loc_id, attrName.c_str(), H5T_NATIVE_DOUBLE, attr_space, H5P_DEFAULT, H5P_DEFAULT);
    H5Awrite(attr_id, H5T_NATIVE_DOUBLE, &value);
    H5Aclose(attr_id);
    H5Sclose(attr_space);
}

// Helper to recursively open or create nested groups safely
static hid_t openOrCreateGroup(hid_t root, const std::string& fullPath) {
    std::stringstream ss(fullPath);
    std::string segment;
    hid_t current = root;

    while (std::getline(ss, segment, '/')) {
        segment = trim(segment);
        if (segment.empty()) continue;

        htri_t exists = H5Lexists(current, segment.c_str(), H5P_DEFAULT);
        hid_t next;
        if (exists > 0) {
            next = H5Gopen2(current, segment.c_str(), H5P_DEFAULT);
        } else {
            next = H5Gcreate2(current, segment.c_str(), H5P_DEFAULT, H5P_DEFAULT, H5P_DEFAULT);
        }
        if (current != root) H5Gclose(current);
        current = next;
    }
    return current;
}

/**
 * Main conversion function: Reads formatted Astra signal log and produces
 * genuine binary HDF5 container compatible with HDFView 3.4+.
 */
int main(int argc, char* argv[]) {
    std::string inputFile = (argc > 1) ? argv[1] : "D:/signals_export_1791177562788.h5";
    std::string outputFile = (argc > 2) ? argv[2] : "D:/signals_export_binary.h5";

    std::cout << "========================================================" << std::endl;
    std::cout << " Astra Signal C++ Binary HDF5 Converter" << std::endl;
    std::cout << "========================================================" << std::endl;
    std::cout << "Input text log : " << inputFile << std::endl;
    std::cout << "Output binary  : " << outputFile << std::endl;

    std::ifstream in(inputFile);
    if (!in.is_open()) {
        std::cerr << "[ERROR] Cannot open input text file: " << inputFile << std::endl;
        return 1;
    }

    // Create standard binary HDF5 container
    hid_t file_id = H5Fcreate(outputFile.c_str(), H5F_ACC_TRUNC, H5P_DEFAULT, H5P_DEFAULT);
    if (file_id < 0) {
        std::cerr << "[ERROR] Failed to create binary HDF5 file: " << outputFile << std::endl;
        return 1;
    }

    std::string line;
    std::string currentGroup = "/";
    std::string datasetId = "";
    std::string sigName = "", sigType = "", sigDevice = "", sigUnit = "";
    double sampleRate = 1.0;
    std::vector<double> samples;
    int signalCount = 0;

    auto writeDataset = [&]() {
        std::string dsetName = datasetId;
        if (!sigName.empty()) {
            dsetName = datasetId + " - " + sigName;
        }

        hid_t grp_id = openOrCreateGroup(file_id, currentGroup);
        hsize_t dims[1] = { samples.size() };
        hid_t space_id = H5Screate_simple(1, dims, NULL);
        hid_t dset_id = H5Dcreate2(grp_id, dsetName.c_str(), H5T_NATIVE_DOUBLE,
                                   space_id, H5P_DEFAULT, H5P_DEFAULT, H5P_DEFAULT);

        if (dset_id >= 0) {
            H5Dwrite(dset_id, H5T_NATIVE_DOUBLE, H5S_ALL, H5S_ALL, H5P_DEFAULT, samples.data());
            if (!sigName.empty()) writeStringAttr(dset_id, "name", sigName);
            if (!sigType.empty()) writeStringAttr(dset_id, "type", sigType);
            if (!sigDevice.empty()) writeStringAttr(dset_id, "device", sigDevice);
            if (!sigUnit.empty()) writeStringAttr(dset_id, "unit", sigUnit);
            writeDoubleAttr(dset_id, "sample_rate", sampleRate);
            writeDoubleAttr(dset_id, "length", static_cast<double>(samples.size()));
            H5Dclose(dset_id);
            signalCount++;
            std::cout << " [OK] " << currentGroup << "/" << datasetId 
                      << " (" << samples.size() << " samples, " << sampleRate << " Hz)" << std::endl;
        }

        H5Sclose(space_id);
        if (grp_id != file_id) H5Gclose(grp_id);

        datasetId = "";
        samples.clear();
        sigName = sigType = sigDevice = sigUnit = "";
        sampleRate = 1.0;
    };

    while (std::getline(in, line)) {
        std::string s = trim(line);
        if (s.empty() || s[0] == '#') continue;

        if (s.rfind("GROUP:", 0) == 0) {
            writeDataset();
            currentGroup = trim(s.substr(6));
        } else if (s.rfind("DATASET:", 0) == 0) {
            writeDataset();
            datasetId = trim(s.substr(8));
        } else if (s.rfind("ATTR:name=", 0) == 0) {
            sigName = trim(s.substr(10));
        } else if (s.rfind("ATTR:type=", 0) == 0) {
            sigType = trim(s.substr(10));
        } else if (s.rfind("ATTR:device=", 0) == 0) {
            sigDevice = trim(s.substr(12));
        } else if (s.rfind("ATTR:unit=", 0) == 0) {
            sigUnit = trim(s.substr(10));
        } else if (s.rfind("ATTR:sample_rate=", 0) == 0) {
            sampleRate = std::stod(trim(s.substr(17)));
        } else if (s.rfind("SAMPLES:[", 0) == 0) {
            size_t start = s.find('[');
            size_t end = s.rfind(']');
            if (start != std::string::npos && end != std::string::npos) {
                std::string numList = s.substr(start + 1, end - start - 1);
                std::stringstream numStream(numList);
                std::string val;
                while (std::getline(numStream, val, ',')) {
                    val = trim(val);
                    if (!val.empty()) {
                        try {
                            samples.push_back(std::stod(val));
                        } catch (...) {}
                    }
                }
            }
        }
    }

    writeDataset(); // Write final dataset

    H5Fclose(file_id);
    in.close();

    std::cout << "\n========================================================" << std::endl;
    std::cout << " [SUCCESS] " << signalCount << " signals converted to binary HDF5!" << std::endl;
    std::cout << " Target File : " << outputFile << std::endl;
    std::cout << " Ready to open in HDFView." << std::endl;
    std::cout << "========================================================" << std::endl;
    return 0;
}
