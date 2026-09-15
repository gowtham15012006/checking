package ui.editor.signalTab.real;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/**
 * Human interface device source that acquires keyboard interactions and converts them
 * into time-series signals without logging sensitive text.
 */
public final class KeyboardSignalSource implements RealSignalSource {

    public enum KeyboardSignalMode {
        KEY_STATE("Key State (0 or 1)", "state"),
        KEY_FREQUENCY("Key Event Frequency", "Hz"),
        KEY_COUNT("Cumulative Press Count", "count"),
        KEY_CODE("Key Code Value", "code");

        private final String displayName;
        private final String unit;

        KeyboardSignalMode(String displayName, String unit) {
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

    private final KeyboardSignalMode mode;
    private final String targetKey; // "ALL" or specific KeyCode name
    private final double sampleRate;
    private final double durationSec;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    // Dynamic state
    private final AtomicInteger activeKeyState = new AtomicInteger(0);
    private final AtomicInteger totalPressCount = new AtomicInteger(0);
    private final AtomicInteger currentKeyCode = new AtomicInteger(0);
    private final AtomicLong recentEventsInWindow = new AtomicLong(0);

    private Thread sampleGeneratorThread;

    public KeyboardSignalSource() {
        this(KeyboardSignalMode.KEY_STATE, "ALL", 50.0, 0.0);
    }

    public KeyboardSignalSource(KeyboardSignalMode mode, String targetKey, double sampleRate, double durationSec) {
        this.mode = mode != null ? mode : KeyboardSignalMode.KEY_STATE;
        this.targetKey = (targetKey != null && !targetKey.isBlank()) ? targetKey.toUpperCase() : "ALL";
        this.sampleRate = sampleRate > 0 ? sampleRate : 50.0;
        this.durationSec = durationSec;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.KEYBOARD;
    }

    @Override
    public String getName() {
        return "Keyboard " + mode.getDisplayName() + " [" + targetKey + "]";
    }

    @Override
    public String getDeviceName() {
        return "System Keyboard (" + mode.getDisplayName() + ")";
    }

    @Override
    public double getSampleRate() {
        return sampleRate;
    }

    @Override
    public String getUnit() {
        return mode.getUnit();
    }

    public KeyboardSignalMode getMode() {
        return mode;
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SensorDetector.detect(RealSourceType.KEYBOARD);
    }

    /**
     * Ingests a JavaFX KeyEvent from the UI capture pad.
     */
    public void onKeyEvent(KeyEvent event, boolean isPressed) {
        if (!running.get() || paused.get() || event == null) return;

        KeyCode code = event.getCode();
        if (!"ALL".equals(targetKey) && !targetKey.equalsIgnoreCase(code.getName()) && !targetKey.equalsIgnoreCase(code.name())) {
            return;
        }

        if (isPressed) {
            activeKeyState.set(1);
            totalPressCount.incrementAndGet();
            currentKeyCode.set(code.getCode());
            recentEventsInWindow.incrementAndGet();
        } else {
            activeKeyState.set(0);
            currentKeyCode.set(0);
        }
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);
        activeKeyState.set(0);
        totalPressCount.set(0);
        currentKeyCode.set(0);
        recentEventsInWindow.set(0);

        sampleGeneratorThread = new Thread(() -> {
            long startNano = System.nanoTime();
            long intervalMs = (long) (1000.0 / sampleRate);
            long sampleIndex = 0;
            long maxSamples = (durationSec > 0) ? (long) (sampleRate * durationSec) : Long.MAX_VALUE;
            long lastWindowNano = startNano;

            if (statusListener != null) {
                statusListener.onStatus("Keyboard acquisition active. Tap keys in the capture pad...");
            }

            while (running.get() && sampleIndex < maxSamples) {
                long nowNano = System.nanoTime();
                double t = sampleIndex / sampleRate;

                // 1-second rolling frequency window reset
                if (nowNano - lastWindowNano > 1_000_000_000L) {
                    recentEventsInWindow.set(0);
                    lastWindowNano = nowNano;
                }

                if (!paused.get()) {
                    double val = switch (mode) {
                        case KEY_STATE -> activeKeyState.get();
                        case KEY_FREQUENCY -> recentEventsInWindow.get();
                        case KEY_COUNT -> totalPressCount.get();
                        case KEY_CODE -> currentKeyCode.get();
                    };

                    sampleListener.onSample(t, val);
                    sampleIndex++;
                }

                try {
                    Thread.sleep(Math.max(1, intervalMs));
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            if (statusListener != null && running.get()) {
                statusListener.onStatus("Keyboard acquisition completed (" + sampleIndex + " samples).");
            }
            boolean wasRunning = running.getAndSet(false);
            if (statusListener != null && wasRunning) {
                statusListener.onComplete();
            }
        }, "Keyboard-Real-Signal-Capture");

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
