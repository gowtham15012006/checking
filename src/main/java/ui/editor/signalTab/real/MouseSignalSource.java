package ui.editor.signalTab.real;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Human interface device source acquiring pointer kinematics (X, Y, speed/velocity, clicks).
 */
public final class MouseSignalSource implements RealSignalSource {

    public enum MouseSignalMode {
        MOUSE_X("Mouse X Position", "px"),
        MOUSE_Y("Mouse Y Position", "px"),
        MOUSE_SPEED("Mouse Speed / Velocity", "px/s"),
        CLICK_COUNT("Cumulative Click Count", "clicks"),
        CLICK_STATE("Click State (0 or 1)", "state");

        private final String displayName;
        private final String unit;

        MouseSignalMode(String displayName, String unit) {
            this.displayName = displayName;
            this.unit = unit;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getUnit() {
            return unit;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private final MouseSignalMode mode;
    private final double sampleRate;
    private final double durationSec;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    // Current coordinates and click states
    private volatile double currentX = 0;
    private volatile double currentY = 0;
    private volatile double lastX = 0;
    private volatile double lastY = 0;
    private volatile long lastMoveTimeNano = 0;
    private volatile double currentSpeed = 0;

    private final AtomicInteger clickState = new AtomicInteger(0);
    private final AtomicInteger totalClickCount = new AtomicInteger(0);

    private Thread sampleGeneratorThread;

    public MouseSignalSource() {
        this(MouseSignalMode.MOUSE_X, 50.0, 0.0);
    }

    public MouseSignalSource(MouseSignalMode mode, double sampleRate, double durationSec) {
        this.mode = mode != null ? mode : MouseSignalMode.MOUSE_X;
        this.sampleRate = sampleRate > 0 ? sampleRate : 50.0;
        this.durationSec = durationSec;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.MOUSE;
    }

    @Override
    public String getName() {
        return "Mouse " + mode.getDisplayName();
    }

    @Override
    public String getDeviceName() {
        return "System Mouse (" + mode.getDisplayName() + ")";
    }

    @Override
    public double getSampleRate() {
        return sampleRate;
    }

    @Override
    public String getUnit() {
        return mode.getUnit();
    }

    public MouseSignalMode getMode() {
        return mode;
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SensorDetector.detect(RealSourceType.MOUSE);
    }

    public void onMouseMove(double x, double y) {
        if (!running.get() || paused.get()) return;

        long now = System.nanoTime();
        if (lastMoveTimeNano > 0) {
            double dt = (now - lastMoveTimeNano) / 1_000_000_000.0;
            if (dt > 0.001) {
                double dx = x - currentX;
                double dy = y - currentY;
                currentSpeed = Math.sqrt(dx * dx + dy * dy) / dt;
            }
        }
        lastMoveTimeNano = now;
        currentX = x;
        currentY = y;
    }

    public void onMouseClick(boolean isPressed) {
        if (!running.get() || paused.get()) return;

        if (isPressed) {
            clickState.set(1);
            totalClickCount.incrementAndGet();
        } else {
            clickState.set(0);
        }
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);
        clickState.set(0);
        totalClickCount.set(0);
        currentSpeed = 0.0;
        lastMoveTimeNano = System.nanoTime();

        sampleGeneratorThread = new Thread(() -> {
            long intervalMs = (long) (1000.0 / sampleRate);
            long sampleIndex = 0;
            long maxSamples = (durationSec > 0) ? (long) (sampleRate * durationSec) : Long.MAX_VALUE;

            if (statusListener != null) {
                statusListener.onStatus("Mouse acquisition active. Move pointer or click inside the capture pad...");
            }

            while (running.get() && sampleIndex < maxSamples) {
                double t = sampleIndex / sampleRate;

                if (!paused.get()) {
                    double val = switch (mode) {
                        case MOUSE_X -> currentX;
                        case MOUSE_Y -> currentY;
                        case MOUSE_SPEED -> currentSpeed;
                        case CLICK_COUNT -> totalClickCount.get();
                        case CLICK_STATE -> clickState.get();
                    };

                    sampleListener.onSample(t, val);
                    sampleIndex++;

                    // Decay speed if mouse has stopped moving
                    if (System.nanoTime() - lastMoveTimeNano > 100_000_000L) {
                        currentSpeed *= 0.75;
                    }
                }

                try {
                    Thread.sleep(Math.max(1, intervalMs));
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            if (statusListener != null && running.get()) {
                statusListener.onStatus("Mouse acquisition completed (" + sampleIndex + " samples).");
            }
            boolean wasRunning = running.getAndSet(false);
            if (statusListener != null && wasRunning) {
                statusListener.onComplete();
            }
        }, "Mouse-Real-Signal-Capture");

        sampleGeneratorThread.setDaemon(true);
        sampleGeneratorThread.start();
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
        if (sampleGeneratorThread != null) {
            sampleGeneratorThread.interrupt();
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
