package ui.editor.signalTab.real;

/**
 * Common abstraction for all real-world sensor, hardware, and input signal sources.
 */
public interface RealSignalSource extends AutoCloseable {

    @FunctionalInterface
    interface SampleListener {
        void onSample(double timestampSec, double sampleValue);
    }

    @FunctionalInterface
    interface ChunkListener {
        void onChunk(double[] samples, double sampleRate);
    }

    interface StatusListener {
        void onStatus(String statusMessage);
        default void onError(String errorMessage) {}
        default void onLevel(double normalizedLevel) {}
        default void onFrameImage(javafx.scene.image.Image image) {}
        default void onComplete() {}
    }

    RealSourceType getSourceType();

    String getName();

    String getDeviceName();

    double getSampleRate();

    String getUnit();

    SourceAvailability checkAvailability();

    void start(SampleListener sampleListener, StatusListener statusListener) throws Exception;

    void pause();

    void resume();

    void stop();

    boolean isRunning();

    boolean isPaused();

    @Override
    default void close() {
        stop();
    }
}
