package ui.editor.signalTab.real;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import ui.editor.signalTab.generators.SignalCsvUtil;
import ui.editor.signalTab.generators.SignalCsvUtil.CsvSignalData;

/**
 * Replays previously recorded real sensor CSV files at configurable speeds (0.25x to 10x or instant)
 * into the Feed Real acquisition pipeline.
 */
public final class CsvReplaySignalSource implements RealSignalSource {

    private final File csvFile;
    private final double replaySpeed; // 1.0 = real-time, 2.0 = 2x speed, 0.0 = instant
    private final double fallbackRate;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    private CsvSignalData loadedData;
    private Thread replayThread;

    public CsvReplaySignalSource(File csvFile) {
        this(csvFile, 1.0, 100.0);
    }

    public CsvReplaySignalSource(File csvFile, double replaySpeed, double fallbackRate) {
        this.csvFile = csvFile;
        this.replaySpeed = replaySpeed >= 0 ? replaySpeed : 1.0;
        this.fallbackRate = fallbackRate > 0 ? fallbackRate : 100.0;
    }

    public CsvSignalData getLoadedData() {
        return loadedData;
    }

    public File getCsvFile() {
        return csvFile;
    }

    public double getReplaySpeed() {
        return replaySpeed;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.CSV_REPLAY;
    }

    @Override
    public String getName() {
        String fname = csvFile != null ? csvFile.getName() : "Replay";
        return "Recorded CSV (" + fname + " @ " + replaySpeed + "x)";
    }

    @Override
    public String getDeviceName() {
        return csvFile != null ? csvFile.getAbsolutePath() : "No File Selected";
    }

    @Override
    public double getSampleRate() {
        return loadedData != null ? loadedData.sampleRate() : fallbackRate;
    }

    @Override
    public String getUnit() {
        return "val";
    }

    @Override
    public SourceAvailability checkAvailability() {
        if (csvFile == null) {
            return SourceAvailability.available("CSV Replay engine ready (select a CSV file to begin)", java.util.List.of("File Replay"));
        }
        if (!csvFile.exists() || !csvFile.isFile()) {
            return SourceAvailability.unavailable("File not found: " + csvFile.getAbsolutePath());
        }
        return SourceAvailability.available("Valid CSV file loaded: " + csvFile.getName(), java.util.List.of(csvFile.getName()));
    }

    /**
     * Loads and validates the CSV file before replay.
     */
    public CsvSignalData loadAndValidate() throws IOException {
        if (csvFile == null || !csvFile.exists()) {
            throw new IOException("CSV file does not exist or was not specified.");
        }
        this.loadedData = SignalCsvUtil.readFromCsv(csvFile, fallbackRate);
        return loadedData;
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        if (loadedData == null) {
            loadAndValidate();
        }

        double[] samples = loadedData.samples();
        double rate = loadedData.sampleRate();
        int total = samples.length;

        if (statusListener != null) {
            statusListener.onStatus("Replaying " + total + " samples from " + csvFile.getName() + " @ " + replaySpeed + "x speed...");
        }

        replayThread = new Thread(() -> {
            long sampleDelayNanos = (replaySpeed > 0) ? (long) ((1_000_000_000.0 / rate) / replaySpeed) : 0;

            for (int i = 0; i < total && running.get(); i++) {
                while (paused.get() && running.get()) {
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }

                if (!running.get()) break;

                double t = i / rate;
                sampleListener.onSample(t, samples[i]);

                if (sampleDelayNanos > 0) {
                    try {
                        long ms = sampleDelayNanos / 1_000_000L;
                        int ns = (int) (sampleDelayNanos % 1_000_000L);
                        if (ms > 0 || ns > 0) {
                            Thread.sleep(ms, ns);
                        }
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
            }

            if (statusListener != null && running.get()) {
                statusListener.onStatus("Replay finished (" + total + " samples replayed).");
            }
            boolean wasRunning = running.getAndSet(false);
            if (statusListener != null && wasRunning) {
                statusListener.onComplete();
            }
        }, "Csv-Replay-Signal-Thread");

        replayThread.setDaemon(true);
        replayThread.start();
    }

    @Override
    public void pause() {
        paused.set(true);
    }

    @Override
    public void resume() {
        paused.set(false);
    }

    @Override
    public void stop() {
        running.set(false);
        paused.set(false);
        if (replayThread != null) {
            replayThread.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isPaused() {
        return paused.get();
    }
}
