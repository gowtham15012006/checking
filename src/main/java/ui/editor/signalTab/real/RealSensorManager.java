package ui.editor.signalTab.real;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import ui.editor.signalTab.SignalRegistry;
import ui.editor.signalTab.SignalRegistry.Signal;

/**
 * Coordinates sensor discovery, active source lifecycle, high-throughput buffer ingestion,
 * and translation into the common project Signal model.
 */
public final class RealSensorManager {

    private final SignalBuffer buffer = new SignalBuffer(32768);
    private RealSignalSource activeSource;
    private final AtomicBoolean acquiring = new AtomicBoolean(false);

    public RealSensorManager() {
        // Default to Microphone source
        this.activeSource = new MicrophoneSignalSource();
    }

    public Map<RealSourceType, SourceAvailability> probeSensors() {
        return SensorDetector.detectAll();
    }

    public synchronized void setActiveSource(RealSignalSource source) {
        if (acquiring.get()) {
            stop();
        }
        this.activeSource = (source != null) ? source : new MicrophoneSignalSource();
    }

    public synchronized RealSignalSource getActiveSource() {
        return activeSource;
    }

    public SignalBuffer getBuffer() {
        return buffer;
    }

    public synchronized void start(Consumer<Double> levelConsumer,
                                   Consumer<javafx.scene.image.Image> frameConsumer,
                                   Consumer<String> statusConsumer,
                                   Consumer<String> errorConsumer,
                                   Runnable completionConsumer) throws Exception {
        if (activeSource == null) {
            throw new IllegalStateException("No active signal source selected.");
        }
        if (acquiring.getAndSet(true)) {
            return;
        }

        buffer.clear();

        RealSignalSource.StatusListener statusListener = new RealSignalSource.StatusListener() {
            @Override
            public void onStatus(String statusMessage) {
                if (statusConsumer != null) {
                    statusConsumer.accept(statusMessage);
                }
            }

            @Override
            public void onError(String errorMessage) {
                acquiring.set(false);
                if (errorConsumer != null) {
                    errorConsumer.accept(errorMessage);
                }
            }

            @Override
            public void onLevel(double normalizedLevel) {
                if (levelConsumer != null) {
                    levelConsumer.accept(normalizedLevel);
                }
            }

            @Override
            public void onFrameImage(javafx.scene.image.Image image) {
                if (frameConsumer != null) {
                    frameConsumer.accept(image);
                }
            }

            @Override
            public void onComplete() {
                acquiring.set(false);
                if (completionConsumer != null) {
                    completionConsumer.run();
                }
            }
        };

        activeSource.start((timeSec, val) -> buffer.append(val), statusListener);
    }

    public synchronized void pause() {
        if (activeSource != null) {
            activeSource.pause();
        }
    }

    public synchronized void resume() {
        if (activeSource != null) {
            activeSource.resume();
        }
    }

    public synchronized void stop() {
        acquiring.set(false);
        if (activeSource != null) {
            activeSource.stop();
        }
    }

    public synchronized void clear() {
        buffer.clear();
    }

    public boolean isAcquiring() {
        return acquiring.get() && (activeSource != null && activeSource.isRunning());
    }

    public boolean isPaused() {
        return activeSource != null && activeSource.isPaused();
    }

    public SignalStatistics computeStatistics() {
        double rate = (activeSource != null) ? activeSource.getSampleRate() : 1.0;
        return SignalStatistics.calculate(buffer.toArray(), rate);
    }

    /**
     * Constructs a full immutable Signal object from the collected buffer, ready for SignalRegistry.
     */
    public Signal buildSignal(String signalName, String unit) {
        if (activeSource == null) {
            throw new IllegalStateException("No active signal source selected.");
        }

        double[] samples = buffer.toArray();
        double rate = activeSource.getSampleRate() > 0 ? activeSource.getSampleRate() : 1.0;
        String finalName = (signalName != null && !signalName.isBlank()) ? signalName.trim() : activeSource.getName();
        String finalUnit = (unit != null && !unit.isBlank()) ? unit.trim() : activeSource.getUnit();
        String sourceType = (activeSource.getSourceType() == RealSourceType.CSV_REPLAY) ? "RECORDED" : "REAL";

        double peak = 0.0;
        for (double s : samples) {
            double abs = Math.abs(s);
            if (abs > peak) peak = abs;
        }

        return new Signal(
                SignalRegistry.nextId(),
                finalName,
                activeSource.getName(),
                sourceType,
                rate,
                samples,
                finalUnit,
                false,
                peak,
                null,
                null,
                activeSource.getDeviceName(),
                "Acquired (" + samples.length + " samples)"
        );
    }
}
