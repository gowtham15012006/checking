package ui.editor.signalTab.real;

/**
 * Handles physical sensors that are not physically present on the host computer or not accessible
 * via standard Java/Windows APIs without faking artificial numbers.
 */
public final class UnsupportedHardwareSource implements RealSignalSource {

    private final RealSourceType sourceType;
    private final String reason;

    public UnsupportedHardwareSource(RealSourceType sourceType) {
        this(sourceType, "Hardware sensor is not present on this computer or lacks accessible OS drivers.");
    }

    public UnsupportedHardwareSource(RealSourceType sourceType, String reason) {
        this.sourceType = sourceType;
        this.reason = reason;
    }

    @Override
    public RealSourceType getSourceType() {
        return sourceType;
    }

    @Override
    public String getName() {
        return sourceType.getDisplayName();
    }

    @Override
    public String getDeviceName() {
        return "Not Detected on Current Hardware";
    }

    @Override
    public double getSampleRate() {
        return sourceType.getDefaultSampleRate();
    }

    @Override
    public String getUnit() {
        return sourceType.getDefaultUnit();
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SourceAvailability.notDetected(reason);
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        String msg = sourceType.getDisplayName() + " is not detected on this system. Cannot start acquisition.";
        if (statusListener != null) {
            statusListener.onError(msg);
        }
        throw new UnsupportedOperationException(msg);
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void stop() {
    }

    @Override
    public boolean isRunning() {
        return false;
    }

    @Override
    public boolean isPaused() {
        return false;
    }
}
