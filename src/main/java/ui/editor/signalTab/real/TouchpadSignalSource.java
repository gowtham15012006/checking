package ui.editor.signalTab.real;

/**
 * Touchpad input source. Honestly reports direct raw sensor limitations under standard
 * Java desktop environments without faking physical sensor presence.
 */
public final class TouchpadSignalSource implements RealSignalSource {

    public static final String LIMITATION_MESSAGE =
            "Touchpad direct sensor access is not available on this system. "
            + "Standard Java desktop environments do not expose low-level trackpad capacitive sensor hardware matrix or pressure telemetry; "
            + "operating system gesture navigation is abstracted by the OS window manager.";

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.TOUCHPAD;
    }

    @Override
    public String getName() {
        return "Touchpad Sensor";
    }

    @Override
    public String getDeviceName() {
        return "Not Supported on Current Platform";
    }

    @Override
    public double getSampleRate() {
        return 100.0;
    }

    @Override
    public String getUnit() {
        return "delta";
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SourceAvailability.notSupported(LIMITATION_MESSAGE);
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (statusListener != null) {
            statusListener.onError(LIMITATION_MESSAGE);
        }
        throw new UnsupportedOperationException(LIMITATION_MESSAGE);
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
