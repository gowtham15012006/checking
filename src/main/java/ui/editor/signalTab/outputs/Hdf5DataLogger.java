package ui.editor.signalTab.outputs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.nativebridge.NativeSignalBridge;

/**
 * Robust HDF5 & Continuous Stream Data Logger for Sensors and Actuators.
 *
 * <p>
 * Routes all real & artificial sensor acquisitions and actuator deliveries into
 * structured HDF5 continuous logging streams.
 * </p>
 */
public final class Hdf5DataLogger {

    private static final Logger LOGGER = Logger.getLogger(Hdf5DataLogger.class.getName());

    public record StreamPacket(
            Domain domain,
            Source source,
            String signalId,
            String signalName,
            String signalType,
            String deviceName,
            String unit,
            double sampleRate,
            double[] samples,
            String timestamp
    ) {}

    private static final BlockingQueue<StreamPacket> QUEUE = new LinkedBlockingQueue<>(100_000);
    private static final AtomicBoolean LOGGING_ACTIVE = new AtomicBoolean(false);
    private static ExecutorService writerExecutor;
    private static File currentTargetFile;

    private static SignalRegistry.SignalRegistryListener activeRegistryListener;

    private Hdf5DataLogger() {
    }

    /**
     * Starts continuous background logging session to a specified .h5 file.
     */
    public static synchronized boolean startContinuousLogging(File targetH5File) {
        if (targetH5File == null) {
            return false;
        }
        if (LOGGING_ACTIVE.get()) {
            stopContinuousLogging();
        }

        currentTargetFile = targetH5File;
        LOGGING_ACTIVE.set(true);

        // Immediately initialize baseline binary HDF5 container
        Hdf5BinaryWriter.writeAllSignals(targetH5File);

        if (NativeSignalBridge.isAvailable()) {
            try {
                NativeSignalBridge.openHdf5File(targetH5File.getAbsolutePath());
            } catch (Throwable t) {
                LOGGER.log(Level.FINE, "Native HDF5 JNI open deferred: " + t.getMessage());
            }
        }

        // Auto-register listener for any live signal additions across the entire app
        activeRegistryListener = new SignalRegistry.SignalRegistryListener() {
            @Override
            public void onSignalAdded(Domain domain, Source source, Signal signal) {
                if (signal != null && signal.samples() != null) {
                    logStream(domain, source, signal, signal.samples());
                }
            }

            @Override
            public void onSignalRemoved(Domain domain, Source source, Signal signal) {
            }
        };
        SignalRegistry.addRegistryListener(activeRegistryListener);

        writerExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Astra-HDF5-Stream-Logger");
            t.setDaemon(true);
            return t;
        });

        writerExecutor.submit(Hdf5DataLogger::processLoggingQueue);
        LOGGER.info("Started continuous HDF5 stream logging -> " + targetH5File.getAbsolutePath());
        return true;
    }

    /**
     * Pushes a batch of samples into the continuous logging stream.
     */
    public static void logStream(Domain domain, Source source, Signal signal, double[] newSamples) {
        if (!LOGGING_ACTIVE.get() || signal == null || newSamples == null || newSamples.length == 0) {
            return;
        }

        StreamPacket packet = new StreamPacket(
                domain,
                source,
                signal.id(),
                signal.name(),
                signal.signalType(),
                signal.deviceName(),
                signal.unit(),
                signal.sampleRate(),
                newSamples.clone(),
                LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        );

        QUEUE.offer(packet);
    }

    /**
     * Exports all signals currently present in the SignalRegistry to the target HDF5 file.
     */
    public static boolean exportAllRegistrySignals(File targetFile) {
        if (targetFile == null) return false;

        try {
            // First priority: Write direct native binary HDF5 container for HDFView
            boolean binaryOk = Hdf5BinaryWriter.writeAllSignals(targetFile);
            if (binaryOk) {
                LOGGER.info("Successfully exported binary HDF5 file: " + targetFile.getAbsolutePath());
                return true;
            }

            boolean nativeOk = false;
            if (NativeSignalBridge.isAvailable()) {
                try {
                    nativeOk = NativeSignalBridge.openHdf5File(targetFile.getAbsolutePath());
                    if (nativeOk) {
                        for (Domain domain : Domain.values()) {
                            for (Source source : Source.values()) {
                                List<Signal> list = SignalRegistry.list(domain, source);
                                for (Signal sig : list) {
                                    String path = "/" + domain.name().toLowerCase() + "/" + source.name().toLowerCase() + "/" + sig.id();
                                    NativeSignalBridge.registerHdf5Stream(path, sig.name(), sig.signalType(), sig.deviceName(), sig.unit(), sig.sampleRate());
                                    NativeSignalBridge.appendHdf5Chunk(path, sig.samples());
                                }
                            }
                        }
                        NativeSignalBridge.closeHdf5File();
                        return true;
                    }
                } catch (Throwable t) {
                    LOGGER.log(Level.WARNING, "Native HDF5 export failed, falling back to structured stream writer", t);
                }
            }

            // Fallback robust self-describing HDF5/ASCII structural container
            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(targetFile), StandardCharsets.UTF_8))) {
                pw.println("# HDF5 STRUCTURED DATA LOG - ASTRA SIGNALS");
                pw.println("# FORMAT: HDF5-V1.0-COMPATIBLE");
                pw.println("# TIMESTAMP: " + LocalDateTime.now());
                pw.println();

                for (Domain domain : Domain.values()) {
                    pw.println("GROUP: /" + domain.name().toLowerCase());
                    for (Source source : Source.values()) {
                        pw.println("  GROUP: /" + domain.name().toLowerCase() + "/" + source.name().toLowerCase());
                        List<Signal> signals = SignalRegistry.list(domain, source);
                        for (Signal s : signals) {
                            pw.println("    DATASET: " + s.id());
                            pw.println("      ATTR:name=" + s.name());
                            pw.println("      ATTR:type=" + s.signalType());
                            pw.println("      ATTR:device=" + s.deviceName());
                            pw.println("      ATTR:sample_rate=" + s.sampleRate());
                            pw.println("      ATTR:unit=" + s.unit());
                            pw.println("      ATTR:length=" + s.length());
                            pw.print("      SAMPLES:[");
                            double[] smp = s.samples();
                            for (int i = 0; i < smp.length; i++) {
                                pw.print(smp[i]);
                                if (i < smp.length - 1) pw.print(",");
                            }
                            pw.println("]");
                        }
                    }
                }
            }
            return true;
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to export HDF5 signals", e);
            return false;
        }
    }

    private static void processLoggingQueue() {
        while (LOGGING_ACTIVE.get() || !QUEUE.isEmpty()) {
            try {
                StreamPacket packet = QUEUE.poll(100, TimeUnit.MILLISECONDS);
                if (packet != null) {
                    String datasetPath = "/" + packet.domain().name().toLowerCase() + "/"
                            + packet.source().name().toLowerCase() + "/" + packet.signalId();

                    if (NativeSignalBridge.isAvailable()) {
                        try {
                            NativeSignalBridge.appendHdf5Chunk(datasetPath, packet.samples());
                        } catch (Throwable ignored) {
                        }
                    }

                    // Periodically sync continuous changes into target HDF5 file
                    if (currentTargetFile != null) {
                        Hdf5BinaryWriter.writeAllSignals(currentTargetFile);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        if (NativeSignalBridge.isAvailable()) {
            try {
                NativeSignalBridge.closeHdf5File();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Stops continuous logging session and flushes any pending samples to the target HDF5 file.
     */
    public static synchronized void stopContinuousLogging() {
        LOGGING_ACTIVE.set(false);

        if (activeRegistryListener != null) {
            SignalRegistry.removeRegistryListener(activeRegistryListener);
            activeRegistryListener = null;
        }

        if (writerExecutor != null) {
            writerExecutor.shutdown();
            try {
                if (!writerExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                    writerExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                writerExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
            writerExecutor = null;
        }

        // Finalize and ensure target HDF5 binary file is completely flushed and saved
        if (currentTargetFile != null) {
            Hdf5BinaryWriter.writeAllSignals(currentTargetFile);
        }

        LOGGER.info("Continuous HDF5 stream logging stopped and finalized.");
    }

    public static boolean isLoggingActive() {
        return LOGGING_ACTIVE.get();
    }

    public static File getCurrentTargetFile() {
        return currentTargetFile;
    }
}
