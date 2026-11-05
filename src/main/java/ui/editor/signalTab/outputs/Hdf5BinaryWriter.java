package ui.editor.signalTab.outputs;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import hdf.hdf5lib.H5;
import hdf.hdf5lib.HDF5Constants;
import hdf.hdf5lib.structs.H5G_info_t;
import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;

/**
 * High-performance, official binary HDF5 exporter using the HDF Group's HDF5 library.
 * Generates 100% compliant binary .h5 and .hdf5 files that open seamlessly in HDFView 3.4+
 * and VS Code H5Web.
 */
public final class Hdf5BinaryWriter {

    private static final Logger LOGGER = Logger.getLogger(Hdf5BinaryWriter.class.getName());
    private static boolean hdf5Available = false;

    static {
        System.setProperty("HDF5_USE_FILE_LOCKING", "FALSE");
        try {
            // Load native HDF5 libraries if available
            try {
                System.loadLibrary("hdf5_java");
            } catch (Throwable t) {
                File jarDir = null;
                try {
                    jarDir = new File(Hdf5BinaryWriter.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
                } catch (Throwable ignored) {}

                File[] dllCandidates = new File[]{
                    new File("hdf5_java.dll"),
                    (jarDir != null) ? new File(jarDir, "hdf5_java.dll") : null,
                    new File("build", "hdf5_java.dll"),
                    new File("Signals_Base/hdf5_java.dll"),
                    new File("../Signals_Base/hdf5_java.dll")
                };
                for (File cand : dllCandidates) {
                    if (cand != null && cand.exists()) {
                        System.load(cand.getAbsolutePath());
                        break;
                    }
                }
            }
            // Probe HDF5 library
            int maj = H5.H5get_libversion(new int[3]);
            hdf5Available = true;
            LOGGER.info("HDF5 Native Java Library initialized successfully.");
        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "HDF5 native library could not be loaded: " + t.getMessage());
            hdf5Available = false;
        }
    }

    private Hdf5BinaryWriter() {}

    public static boolean isAvailable() {
        return hdf5Available;
    }

    public static long createNonLockingFileAccessPropertyList() {
        long fapl = -1;
        try {
            fapl = H5.H5Pcreate(HDF5Constants.H5P_FILE_ACCESS);
            if (fapl >= 0) {
                try {
                    H5.H5Pset_file_locking(fapl, false, true);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return fapl >= 0 ? fapl : HDF5Constants.H5P_DEFAULT;
    }

    /**
     * Checks if a file exists, is non-empty, and begins with the standard 8-byte HDF5 magic number: \x89HDF\r\n\x1a\n
     */
    public static boolean isValidHdf5(File f) {
        if (f == null || !f.exists() || f.length() < 8) return false;
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] header = new byte[8];
            int read = in.read(header);
            if (read < 8) return false;
            return header[0] == (byte) 0x89
                    && header[1] == 'H'
                    && header[2] == 'D'
                    && header[3] == 'F'
                    && header[4] == 0x0D
                    && header[5] == 0x0A
                    && header[6] == 0x1A
                    && header[7] == 0x0A;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Exports all active signals across all domains and sources directly to a binary HDF5 file.
     * Uses atomic writes to prevent corrupt or 0-byte files if an error or concurrent access occurs.
     */
    public static synchronized boolean writeAllSignals(File targetFile) {
        if (targetFile == null || !hdf5Available) return false;

        File parentDir = targetFile.getAbsoluteFile().getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        File tempFile = new File(parentDir, targetFile.getName() + ".tmp." + System.currentTimeMillis());
        long fileId = -1;
        long faplId = -1;
        boolean writeSuccess = false;

        try {
            faplId = createNonLockingFileAccessPropertyList();
            String tempPath = tempFile.getAbsolutePath();
            fileId = H5.H5Fcreate(tempPath, HDF5Constants.H5F_ACC_TRUNC, HDF5Constants.H5P_DEFAULT, faplId);
            if (fileId < 0) return false;

            for (Domain domain : Domain.values()) {
                String domainName = domain.name().toLowerCase();
                long domainGrp = getOrCreateGroup(fileId, domainName);
                if (domainGrp < 0) continue;

                try {
                    for (Source source : Source.values()) {
                        String sourceName = source.name().toLowerCase();
                        long sourceGrp = getOrCreateGroup(domainGrp, sourceName);
                        if (sourceGrp < 0) continue;

                        try {
                            Set<String> usedDatasetNames = new HashSet<>();
                            List<Signal> list = SignalRegistry.list(domain, source);
                            for (Signal sig : list) {
                                double[] samples = sig.samples();
                                if (samples == null || samples.length == 0) continue;

                                long[] dims = new long[] { samples.length };
                                long spaceId = H5.H5Screate_simple(1, dims, null);
                                if (spaceId < 0) continue;

                                try {
                                    String rawName = (sig.name() != null && !sig.name().isBlank())
                                            ? sig.id() + " - " + sig.name().trim()
                                            : sig.id();
                                    // Sanitize dataset name for HDF5
                                    String baseName = rawName.replace('/', '_').replace('\\', '_');
                                    String datasetName = baseName;
                                    int suffix = 1;
                                    while (usedDatasetNames.contains(datasetName)
                                            || H5.H5Lexists(sourceGrp, datasetName, HDF5Constants.H5P_DEFAULT)) {
                                        datasetName = baseName + "_" + (++suffix);
                                    }
                                    usedDatasetNames.add(datasetName);

                                    long dsetId = H5.H5Dcreate(sourceGrp, datasetName, HDF5Constants.H5T_NATIVE_DOUBLE,
                                            spaceId, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT);

                                    if (dsetId >= 0) {
                                        try {
                                            H5.H5Dwrite(dsetId, HDF5Constants.H5T_NATIVE_DOUBLE, HDF5Constants.H5S_ALL,
                                                    HDF5Constants.H5S_ALL, HDF5Constants.H5P_DEFAULT, samples);

                                            // Write attributes
                                            writeStringAttribute(dsetId, "id", sig.id());
                                            writeStringAttribute(dsetId, "name", sig.name());
                                            writeStringAttribute(dsetId, "type", sig.signalType());
                                            writeStringAttribute(dsetId, "device", sig.deviceName());
                                            writeStringAttribute(dsetId, "unit", sig.unit());
                                            writeStringAttribute(dsetId, "source_type", sig.sourceType());
                                            writeStringAttribute(dsetId, "creation_time", sig.creationTime());
                                            writeStringAttribute(dsetId, "status", sig.status());
                                            writeStringAttribute(dsetId, "is_sample", String.valueOf(sig.isSample()));
                                            writeDoubleAttribute(dsetId, "sample_rate", sig.sampleRate());
                                            writeDoubleAttribute(dsetId, "length", samples.length);
                                            if (sig.amplitude() != null) writeDoubleAttribute(dsetId, "amplitude", sig.amplitude());
                                            if (sig.frequency() != null) writeDoubleAttribute(dsetId, "frequency", sig.frequency());
                                        } finally {
                                            H5.H5Dclose(dsetId);
                                        }
                                    }
                                } finally {
                                    H5.H5Sclose(spaceId);
                                }
                            }
                        } finally {
                            if (sourceGrp >= 0 && sourceGrp != fileId && sourceGrp != domainGrp) {
                                H5.H5Gclose(sourceGrp);
                            }
                        }
                    }
                } finally {
                    if (domainGrp >= 0 && domainGrp != fileId) {
                        H5.H5Gclose(domainGrp);
                    }
                }
            }

            H5.H5Fclose(fileId);
            fileId = -1;
            writeSuccess = true;
        } catch (Throwable t) {
            LOGGER.log(Level.SEVERE, "Failed to write official binary HDF5 file: " + targetFile.getAbsolutePath(), t);
            if (fileId >= 0) {
                try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            }
            writeSuccess = false;
        } finally {
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }

        if (writeSuccess && tempFile.exists() && tempFile.length() > 0) {
            boolean replaced = false;
            for (int attempt = 0; attempt < 5; attempt++) {
                try {
                    Files.move(tempFile.toPath(), targetFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    replaced = true;
                    break;
                } catch (Exception ex) {
                    try {
                        Files.move(tempFile.toPath(), targetFile.toPath(),
                                StandardCopyOption.REPLACE_EXISTING);
                        replaced = true;
                        break;
                    } catch (Exception ex2) {
                        try {
                            Thread.sleep(30);
                        } catch (InterruptedException ignored) {}
                    }
                }
            }

            if (!replaced) {
                for (int attempt = 0; attempt < 5; attempt++) {
                    try {
                        Files.copy(tempFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        replaced = true;
                        break;
                    } catch (Exception ex) {
                        try {
                            byte[] allBytes = Files.readAllBytes(tempFile.toPath());
                            if (allBytes.length > 0) {
                                java.nio.file.Path targetPath = targetFile.toPath();
                                Files.write(targetPath, allBytes,
                                        java.nio.file.StandardOpenOption.CREATE,
                                        java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                                        java.nio.file.StandardOpenOption.WRITE);
                                replaced = true;
                                break;
                            }
                        } catch (Exception streamEx) {
                            try { Thread.sleep(40); } catch (InterruptedException ignored) {}
                        }
                    }
                }
            }

            if (tempFile.exists()) {
                tempFile.delete();
            }
            return replaced;
        } else {
            if (tempFile.exists()) {
                tempFile.delete();
            }
            return false;
        }
    }

    /**
     * Writes or updates a single signal directly in an existing HDF5 file in-place,
     * without needing whole-file replacement. If the file doesn't exist, it creates it.
     */
    public static synchronized boolean writeSingleSignal(File targetFile, Domain domain, Source source, Signal sig) {
        if (targetFile == null || !hdf5Available || sig == null || domain == null || source == null) {
            return false;
        }

        double[] samples = sig.samples();
        if (samples == null || samples.length == 0) return false;

        File parentDir = targetFile.getAbsoluteFile().getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        if (!isValidHdf5(targetFile)) {
            return writeAllSignals(targetFile);
        }

        long fileId = -1;
        long faplId = -1;

        try {
            faplId = createNonLockingFileAccessPropertyList();
            fileId = H5.H5Fopen(targetFile.getAbsolutePath(), HDF5Constants.H5F_ACC_RDWR, faplId);
            if (fileId < 0) return false;

            String domainName = domain.name().toLowerCase();
            long domainGrp = getOrCreateGroup(fileId, domainName);
            if (domainGrp < 0) return false;

            try {
                String sourceName = source.name().toLowerCase();
                long sourceGrp = getOrCreateGroup(domainGrp, sourceName);
                if (sourceGrp < 0) return false;

                try {
                    String rawName = (sig.name() != null && !sig.name().isBlank())
                            ? sig.id() + " - " + sig.name().trim()
                            : sig.id();
                    String datasetName = rawName.replace('/', '_').replace('\\', '_');

                    // If dataset already exists with this exact name, or matching this signal, remove old link first
                    if (H5.H5Lexists(sourceGrp, datasetName, HDF5Constants.H5P_DEFAULT)) {
                        try {
                            H5.H5Ldelete(sourceGrp, datasetName, HDF5Constants.H5P_DEFAULT);
                        } catch (Throwable ignored) {}
                    }
                    deleteFromGroupPath(fileId, "/" + domainName + "/" + sourceName, sig);

                    long[] dims = new long[] { samples.length };
                    long spaceId = H5.H5Screate_simple(1, dims, null);
                    if (spaceId < 0) return false;

                    try {
                        long dsetId = H5.H5Dcreate(sourceGrp, datasetName, HDF5Constants.H5T_NATIVE_DOUBLE,
                                spaceId, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT);
                        if (dsetId >= 0) {
                            try {
                                H5.H5Dwrite(dsetId, HDF5Constants.H5T_NATIVE_DOUBLE, HDF5Constants.H5S_ALL,
                                        HDF5Constants.H5S_ALL, HDF5Constants.H5P_DEFAULT, samples);

                                // Write attributes
                                writeStringAttribute(dsetId, "id", sig.id());
                                writeStringAttribute(dsetId, "name", sig.name());
                                writeStringAttribute(dsetId, "type", sig.signalType());
                                writeStringAttribute(dsetId, "device", sig.deviceName());
                                writeStringAttribute(dsetId, "unit", sig.unit());
                                writeStringAttribute(dsetId, "source_type", sig.sourceType());
                                writeStringAttribute(dsetId, "creation_time", sig.creationTime());
                                writeStringAttribute(dsetId, "status", sig.status());
                                writeStringAttribute(dsetId, "is_sample", String.valueOf(sig.isSample()));
                                writeDoubleAttribute(dsetId, "sample_rate", sig.sampleRate());
                                writeDoubleAttribute(dsetId, "length", samples.length);
                                if (sig.amplitude() != null) writeDoubleAttribute(dsetId, "amplitude", sig.amplitude());
                                if (sig.frequency() != null) writeDoubleAttribute(dsetId, "frequency", sig.frequency());
                            } finally {
                                H5.H5Dclose(dsetId);
                            }
                        }
                    } finally {
                        H5.H5Sclose(spaceId);
                    }

                    try {
                        H5.H5Fflush(fileId, HDF5Constants.H5F_SCOPE_GLOBAL);
                    } catch (Throwable ignored) {}

                    return true;
                } finally {
                    if (sourceGrp >= 0 && sourceGrp != fileId && sourceGrp != domainGrp) {
                        H5.H5Gclose(sourceGrp);
                    }
                }
            } finally {
                if (domainGrp >= 0 && domainGrp != fileId) {
                    H5.H5Gclose(domainGrp);
                }
            }
        } catch (Throwable t) {
            LOGGER.log(Level.FINE, "In-place write to " + targetFile.getName() + " encountered issue, falling back to clean full export: " + t.getMessage());
            return writeAllSignals(targetFile);
        } finally {
            if (fileId >= 0) try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }
    }

    /**
     * Deletes a specific signal dataset directly from an existing HDF5 file using H5Ldelete.
     * Operates in-place on the file without needing whole-file replacement, and falls back
     * to full registry sync if in-place file access is locked or fails.
     */
    public static synchronized boolean deleteSignal(File targetFile, Domain domain, Source source, Signal sig) {
        if (targetFile == null || !isValidHdf5(targetFile) || !hdf5Available || sig == null) {
            return false;
        }

        long fileId = -1;
        long faplId = -1;
        boolean deletedAny = false;

        try {
            faplId = createNonLockingFileAccessPropertyList();
            fileId = H5.H5Fopen(targetFile.getAbsolutePath(), HDF5Constants.H5F_ACC_RDWR, faplId);
            if (fileId >= 0) {
                // 1. Try target bucket if domain and source provided
                if (domain != null && source != null) {
                    String groupPath = "/" + domain.name().toLowerCase(Locale.ROOT) + "/" + source.name().toLowerCase(Locale.ROOT);
                    deletedAny |= deleteFromGroupPath(fileId, groupPath, sig);
                }

                // 2. Also search all other buckets in the file to guarantee total removal
                for (Domain d : Domain.values()) {
                    for (Source s : Source.values()) {
                        if (domain == d && source == s) continue;
                        String gPath = "/" + d.name().toLowerCase(Locale.ROOT) + "/" + s.name().toLowerCase(Locale.ROOT);
                        deletedAny |= deleteFromGroupPath(fileId, gPath, sig);
                    }
                }

                // 3. Also check root-level groups like "/real" or "/artificial" if present
                if (source != null) {
                    String rootGroup = "/" + source.name().toLowerCase(Locale.ROOT);
                    deletedAny |= deleteFromGroupPath(fileId, rootGroup, sig);
                }

                if (deletedAny) {
                    try {
                        H5.H5Fflush(fileId, HDF5Constants.H5F_SCOPE_GLOBAL);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable t) {
            LOGGER.log(Level.FINE, "In-place delete on " + targetFile.getName() + " could not open in RDWR mode (" + t.getMessage() + "), falling back to full export.");
        } finally {
            if (fileId >= 0) try { H5.H5Fclose(fileId); } catch (Throwable ignored) {}
            if (faplId >= 0 && faplId != HDF5Constants.H5P_DEFAULT) {
                try { H5.H5Pclose(faplId); } catch (Throwable ignored) {}
            }
        }

        // If in-place deletion wasn't performed or failed, writeAllSignals ensures the file
        // only contains remaining signals from the registry
        if (!deletedAny) {
            deletedAny = writeAllSignals(targetFile);
        }
        return deletedAny;
    }

    private static boolean deleteFromGroupPath(long fileId, String groupPath, Signal sig) {
        if (fileId < 0 || groupPath == null || sig == null) return false;
        long grpId = -1;
        try {
            if (!H5.H5Lexists(fileId, groupPath, HDF5Constants.H5P_DEFAULT)) {
                return false;
            }
            grpId = H5.H5Gopen(fileId, groupPath, HDF5Constants.H5P_DEFAULT);
            if (grpId < 0) return false;

            String targetId = sig.id();
            String rawName = (sig.name() != null && !sig.name().isBlank())
                    ? sig.id() + " - " + sig.name().trim()
                    : sig.id();
            String safeDatasetName = rawName != null ? rawName.replace('/', '_').replace('\\', '_') : "";
            String rawSigName = (sig.name() != null) ? sig.name().trim() : "";

            Set<String> toDelete = new HashSet<>();

            // Check exact dataset name
            if (!safeDatasetName.isBlank() && H5.H5Lexists(grpId, safeDatasetName, HDF5Constants.H5P_DEFAULT)) {
                toDelete.add(safeDatasetName);
            }

            // Check file-backed path leaf
            if (sig.getHdf5DatasetPath() != null) {
                String path = sig.getHdf5DatasetPath();
                String dsetName = path.substring(path.lastIndexOf('/') + 1);
                if (H5.H5Lexists(grpId, dsetName, HDF5Constants.H5P_DEFAULT)) {
                    toDelete.add(dsetName);
                }
            }

            // Iterate all links and find matches by ID, name prefix, or attributes
            H5G_info_t info = H5.H5Gget_info(grpId);
            long count = info.nlinks;
            for (long i = 0; i < count; i++) {
                String dsetName = H5.H5Lget_name_by_idx(grpId, ".", HDF5Constants.H5_INDEX_NAME, HDF5Constants.H5_ITER_INC, i, HDF5Constants.H5P_DEFAULT);
                if (dsetName == null || dsetName.isBlank()) continue;

                if (targetId != null && !targetId.isBlank()) {
                    String lowerTarget = targetId.toLowerCase(Locale.ROOT);
                    String lowerDset = dsetName.toLowerCase(Locale.ROOT);
                    if (lowerDset.equals(lowerTarget) || lowerDset.startsWith(lowerTarget + " - ")
                            || lowerDset.startsWith(lowerTarget + "_") || lowerDset.startsWith(lowerTarget + " ")
                            || lowerDset.equals(lowerTarget + ".dat")) {
                        toDelete.add(dsetName);
                        continue;
                    }
                }

                if (!rawSigName.isBlank()) {
                    String lowerSig = rawSigName.toLowerCase(Locale.ROOT);
                    String lowerDset = dsetName.toLowerCase(Locale.ROOT);
                    String normDset = lowerDset.replace('_', ' ');
                    String normSig = lowerSig.replace('_', ' ');
                    if (lowerDset.equals(lowerSig) || normDset.equals(normSig)
                            || lowerDset.endsWith(" - " + lowerSig) || normDset.endsWith(" - " + normSig)
                            || lowerDset.endsWith("_" + lowerSig) || normDset.endsWith(" " + normSig)) {
                        toDelete.add(dsetName);
                        continue;
                    }
                }

                // Check attribute "id" or "name" on dataset
                long dsetId = -1;
                try {
                    dsetId = H5.H5Dopen(grpId, dsetName, HDF5Constants.H5P_DEFAULT);
                    if (dsetId >= 0) {
                        if (targetId != null && !targetId.isBlank()) {
                            String attrId = Hdf5BinaryReader.readStringAttribute(dsetId, "id", null);
                            if (targetId.equalsIgnoreCase(attrId)) {
                                toDelete.add(dsetName);
                                continue;
                            }
                        }
                        if (!rawSigName.isBlank()) {
                            String attrName = Hdf5BinaryReader.readStringAttribute(dsetId, "name", null);
                            if (rawSigName.equalsIgnoreCase(attrName)) {
                                toDelete.add(dsetName);
                                continue;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (dsetId >= 0) try { H5.H5Dclose(dsetId); } catch (Throwable ignored) {}
                }
            }

            boolean anyDeleted = false;
            for (String dsetName : toDelete) {
                try {
                    if (H5.H5Lexists(grpId, dsetName, HDF5Constants.H5P_DEFAULT)) {
                        H5.H5Ldelete(grpId, dsetName, HDF5Constants.H5P_DEFAULT);
                        anyDeleted = true;
                    }
                } catch (Throwable t) {
                    LOGGER.log(Level.FINE, "Failed to delete link: " + dsetName, t);
                }
            }

            return anyDeleted;

        } catch (Throwable t) {
            return false;
        } finally {
            if (grpId >= 0) try { H5.H5Gclose(grpId); } catch (Throwable ignored) {}
        }
    }

    private static long getOrCreateGroup(long locId, String path) {
        if (locId < 0) return -1;
        try {
            boolean exists = H5.H5Lexists(locId, path, HDF5Constants.H5P_DEFAULT);
            if (exists) {
                return H5.H5Gopen(locId, path, HDF5Constants.H5P_DEFAULT);
            } else {
                return H5.H5Gcreate(locId, path, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT);
            }
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void writeStringAttribute(long locId, String name, String value) {
        if (value == null) value = "";
        try {
            byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            long strType = H5.H5Tcopy(HDF5Constants.H5T_C_S1);
            H5.H5Tset_size(strType, Math.max(1, bytes.length + 1));
            H5.H5Tset_strpad(strType, HDF5Constants.H5T_STR_NULLTERM);

            long attrSpace = H5.H5Screate(HDF5Constants.H5S_SCALAR);
            long attrId = H5.H5Acreate(locId, name, strType, attrSpace, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT);
            if (attrId >= 0) {
                byte[] padded = new byte[bytes.length + 1];
                System.arraycopy(bytes, 0, padded, 0, bytes.length);
                H5.H5Awrite(attrId, strType, padded);
                H5.H5Aclose(attrId);
            }
            H5.H5Sclose(attrSpace);
            H5.H5Tclose(strType);
        } catch (Throwable ignored) {}
    }

    private static void writeDoubleAttribute(long locId, String name, double value) {
        try {
            long attrSpace = H5.H5Screate(HDF5Constants.H5S_SCALAR);
            long attrId = H5.H5Acreate(locId, name, HDF5Constants.H5T_NATIVE_DOUBLE, attrSpace, HDF5Constants.H5P_DEFAULT, HDF5Constants.H5P_DEFAULT);
            if (attrId >= 0) {
                H5.H5Awrite(attrId, HDF5Constants.H5T_NATIVE_DOUBLE, new double[] { value });
                H5.H5Aclose(attrId);
            }
            H5.H5Sclose(attrSpace);
        } catch (Throwable ignored) {}
    }
}
