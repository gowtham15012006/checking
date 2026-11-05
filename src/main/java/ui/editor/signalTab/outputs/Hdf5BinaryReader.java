package ui.editor.signalTab.outputs;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import hdf.hdf5lib.H5;
import hdf.hdf5lib.HDF5Constants;
import hdf.hdf5lib.structs.H5G_info_t;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;

/**
 * High-performance on-demand HDF5 binary reader.
 *
 * <p>
 * Enables file-backed signals to read samples and attributes directly from
 * HDF5 (.h5) datasets on disk, eliminating the need to store bulk sample arrays
 * in Java heap RAM.
 * </p>
 */
public final class Hdf5BinaryReader {

    private static final Logger LOGGER = Logger.getLogger(Hdf5BinaryReader.class.getName());

    private Hdf5BinaryReader() {
    }

    /**
     * Reads all waveform samples on-demand from a dataset path in an HDF5 file.
     *
     * @param file        the target HDF5 file (.h5)
     * @param datasetPath hierarchical HDF5 path (e.g. "/sensor/real/SIG-001 - Wave")
     * @return double array of samples, or empty array if read fails
     */
    public static synchronized double[] readSamples(File file, String datasetPath) {
        if (!Hdf5BinaryWriter.isValidHdf5(file) || datasetPath == null || !Hdf5BinaryWriter.isAvailable()) {
            return new double[0];
        }

        long fileId = -1;
        long faplId = -1;
        long dsetId = -1;
        long spaceId = -1;

        try {
            faplId = Hdf5BinaryWriter.createNonLockingFileAccessPropertyList();
            fileId = H5.H5Fopen(file.getAbsolutePath(), HDF5Constants.H5F_ACC_RDONLY, faplId);
            if (fileId < 0) return new double[0];

            if (!H5.H5Lexists(fileId, datasetPath, HDF5Constants.H5P_DEFAULT)) {
                return new double[0];
            }

            dsetId = H5.H5Dopen(fileId, datasetPath, HDF5Constants.H5P_DEFAULT);
            if (dsetId < 0) return new double[0];

            spaceId = H5.H5Dget_space(dsetId);
            if (spaceId < 0) return new double[0];

            long[] dims = new long[1];
            H5.H5Sget_simple_extent_dims(spaceId, dims, null);
            int len = (int) dims[0];
            if (len <= 0) return new double[0];

            double[] samples = new double[len];
            H5.H5Dread(dsetId, HDF5Constants.H5T_NATIVE_DOUBLE, HDF5Constants.H5S_ALL, HDF5Constants.H5S_ALL, HDF5Constants.H5P_DEFAULT, samples);
            return samples;

        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "Failed to read HDF5 samples from " + datasetPath + ": " + t.getMessage());
            return new double[0];
        } finally {
            if (spaceId >= 0) {
                try { H5.H5Sclose(spaceId); } catch (Throwable ignored) {}
            }
            if (dsetId >= 0) {
                try { H5.H5Dclose(dsetId); } catch (Throwable ignored) {}
            }
            if (fileId >= 0) {
                try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            }
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }
    }

    /**
     * Reads a single sample value at a specific index using an HDF5 hyperslab selection,
     * without reading the entire array into RAM.
     */
    public static synchronized double readSampleAt(File file, String datasetPath, int index) {
        if (!Hdf5BinaryWriter.isValidHdf5(file) || datasetPath == null || index < 0 || !Hdf5BinaryWriter.isAvailable()) {
            return 0.0;
        }

        long fileId = -1;
        long faplId = -1;
        long dsetId = -1;
        long spaceId = -1;
        long memSpace = -1;

        try {
            faplId = Hdf5BinaryWriter.createNonLockingFileAccessPropertyList();
            fileId = H5.H5Fopen(file.getAbsolutePath(), HDF5Constants.H5F_ACC_RDONLY, faplId);
            if (fileId < 0) return 0.0;

            if (!H5.H5Lexists(fileId, datasetPath, HDF5Constants.H5P_DEFAULT)) {
                return 0.0;
            }

            dsetId = H5.H5Dopen(fileId, datasetPath, HDF5Constants.H5P_DEFAULT);
            if (dsetId < 0) return 0.0;

            spaceId = H5.H5Dget_space(dsetId);
            if (spaceId < 0) return 0.0;

            long[] dims = new long[1];
            H5.H5Sget_simple_extent_dims(spaceId, dims, null);
            if (index >= dims[0]) return 0.0;

            long[] start = new long[]{ index };
            long[] count = new long[]{ 1 };
            H5.H5Sselect_hyperslab(spaceId, HDF5Constants.H5S_SELECT_SET, start, null, count, null);

            memSpace = H5.H5Screate_simple(1, count, null);
            double[] val = new double[1];
            H5.H5Dread(dsetId, HDF5Constants.H5T_NATIVE_DOUBLE, memSpace, spaceId, HDF5Constants.H5P_DEFAULT, val);
            return val[0];

        } catch (Throwable t) {
            return 0.0;
        } finally {
            if (memSpace >= 0) {
                try { H5.H5Sclose(memSpace); } catch (Throwable ignored) {}
            }
            if (spaceId >= 0) {
                try { H5.H5Sclose(spaceId); } catch (Throwable ignored) {}
            }
            if (dsetId >= 0) {
                try { H5.H5Dclose(dsetId); } catch (Throwable ignored) {}
            }
            if (fileId >= 0) {
                try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            }
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }
    }

    /**
     * Reads all signal descriptors from an HDF5 file for a specific Domain and Source bucket.
     * The returned signals are file-backed, holding zero sample data in RAM.
     */
    public static synchronized List<Signal> readSignalsForBucket(File file, Domain domain, Source source) {
        List<Signal> list = new ArrayList<>();
        if (!Hdf5BinaryWriter.isValidHdf5(file) || !Hdf5BinaryWriter.isAvailable()) {
            return list;
        }

        long fileId = -1;
        long faplId = -1;
        try {
            faplId = Hdf5BinaryWriter.createNonLockingFileAccessPropertyList();
            fileId = H5.H5Fopen(file.getAbsolutePath(), HDF5Constants.H5F_ACC_RDONLY, faplId);
            if (fileId < 0) return list;

            String groupPath = "/" + domain.name().toLowerCase() + "/" + source.name().toLowerCase();
            if (!H5.H5Lexists(fileId, groupPath, HDF5Constants.H5P_DEFAULT)) {
                return list;
            }

            long grpId = H5.H5Gopen(fileId, groupPath, HDF5Constants.H5P_DEFAULT);
            if (grpId < 0) return list;

            try {
                H5G_info_t info = H5.H5Gget_info(grpId);
                long count = info.nlinks;

                for (long i = 0; i < count; i++) {
                    String dsetName = H5.H5Lget_name_by_idx(grpId, ".", HDF5Constants.H5_INDEX_NAME, HDF5Constants.H5_ITER_INC, i, HDF5Constants.H5P_DEFAULT);
                    if (dsetName == null || dsetName.isBlank()) continue;

                    long dsetId = H5.H5Dopen(grpId, dsetName, HDF5Constants.H5P_DEFAULT);
                    if (dsetId < 0) continue;

                    try {
                        long spaceId = H5.H5Dget_space(dsetId);
                        long[] dims = new long[1];
                        H5.H5Sget_simple_extent_dims(spaceId, dims, null);
                        H5.H5Sclose(spaceId);
                        int sampleCount = (int) dims[0];

                        String id = readStringAttribute(dsetId, "id", null);
                        if (id == null || id.isBlank()) {
                            if (dsetName.startsWith("SIG-")) {
                                int dashIdx = dsetName.indexOf(" - ");
                                id = (dashIdx > 0) ? dsetName.substring(0, dashIdx) : dsetName;
                            } else {
                                id = "SIG-" + String.format(java.util.Locale.ROOT, "%03d", i + 1);
                            }
                        }

                        String name = readStringAttribute(dsetId, "name", dsetName);
                        String type = readStringAttribute(dsetId, "type", "Acquired Waveform");
                        String device = readStringAttribute(dsetId, "device", "Default Device");
                        String unit = readStringAttribute(dsetId, "unit", "V");
                        String sourceType = readStringAttribute(dsetId, "source_type", source.name());
                        String creationTime = readStringAttribute(dsetId, "creation_time", null);
                        String status = readStringAttribute(dsetId, "status", "Acquired (" + sampleCount + " samples)");
                        String isSampleAttr = readStringAttribute(dsetId, "is_sample", "false");
                        boolean isSample = Boolean.parseBoolean(isSampleAttr);

                        Double sampleRate = readDoubleAttribute(dsetId, "sample_rate");
                        double rate = (sampleRate != null && sampleRate > 0) ? sampleRate : 100.0;

                        Double amp = readDoubleAttribute(dsetId, "amplitude");
                        Double freq = readDoubleAttribute(dsetId, "frequency");

                        String fullDatasetPath = groupPath + "/" + dsetName;

                        // Create file-backed Signal with ZERO samples in RAM!
                        Signal sig = new Signal(
                                id, name, type, sourceType, rate,
                                sampleCount, unit, isSample,
                                amp, freq, creationTime, device, status,
                                file, fullDatasetPath
                        );
                        list.add(sig);

                    } finally {
                        H5.H5Dclose(dsetId);
                    }
                }
            } finally {
                H5.H5Gclose(grpId);
            }
        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "Error reading HDF5 bucket " + domain + "/" + source + ": " + t.getMessage());
        } finally {
            if (fileId >= 0) {
                try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            }
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }

        return list;
    }

    public static String readStringAttribute(long locId, String name, String defaultValue) {
        if (locId < 0) return defaultValue;
        try {
            if (!H5.H5Aexists(locId, name)) return defaultValue;
            long attrId = H5.H5Aopen(locId, name, HDF5Constants.H5P_DEFAULT);
            if (attrId < 0) return defaultValue;
            long typeId = -1;
            try {
                typeId = H5.H5Aget_type(attrId);
                long size = (typeId >= 0) ? H5.H5Tget_size(typeId) : 0;
                if (size <= 0) return defaultValue;
                byte[] buf = new byte[(int) size];
                H5.H5Aread(attrId, typeId, buf);
                String val = new String(buf, StandardCharsets.UTF_8).trim();
                int nullIdx = val.indexOf('\0');
                if (nullIdx >= 0) val = val.substring(0, nullIdx);
                return val.isBlank() ? defaultValue : val;
            } finally {
                if (typeId >= 0) {
                    try { H5.H5Tclose(typeId); } catch (Throwable ignored) {}
                }
                H5.H5Aclose(attrId);
            }
        } catch (Throwable t) {
            return defaultValue;
        }
    }

    private static Double readDoubleAttribute(long locId, String name) {
        if (locId < 0) return null;
        try {
            if (!H5.H5Aexists(locId, name)) return null;
            long attrId = H5.H5Aopen(locId, name, HDF5Constants.H5P_DEFAULT);
            if (attrId < 0) return null;
            try {
                double[] buf = new double[1];
                H5.H5Aread_double(attrId, HDF5Constants.H5T_NATIVE_DOUBLE, buf);
                return buf[0];
            } finally {
                H5.H5Aclose(attrId);
            }
        } catch (Throwable t) {
            return null;
        }
    }
}
