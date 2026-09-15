package ui.editor.signalTab.real;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;

/**
 * Optical and visual sensor source capturing camera video frames and extracting
 * time-series numerical telemetry signals (Average Brightness, RGB channels, Frame Rate).
 */
public final class WebcamSignalSource implements RealSignalSource {

    public enum WebcamFeature {
        AVERAGE_BRIGHTNESS("Average Brightness", "level (0-255)"),
        RED_AVERAGE("Red Channel Average", "level (0-255)"),
        GREEN_AVERAGE("Green Channel Average", "level (0-255)"),
        BLUE_AVERAGE("Blue Channel Average", "level (0-255)"),
        FRAME_RATE("Frame Rate", "FPS");

        private final String displayName;
        private final String unit;

        WebcamFeature(String displayName, String unit) {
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

    private final int deviceIndex;
    private final int imageWidth;
    private final int imageHeight;
    private final double targetFps;
    private final double durationSec;
    private final WebcamFeature feature;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    private OpenCVFrameGrabber activeGrabber;
    private Thread captureThread;

    public WebcamSignalSource() {
        this(0, 640, 480, 30.0, 0.0, WebcamFeature.AVERAGE_BRIGHTNESS);
    }

    public WebcamSignalSource(int deviceIndex, int imageWidth, int imageHeight, double targetFps, double durationSec, WebcamFeature feature) {
        this.deviceIndex = Math.max(0, deviceIndex);
        this.imageWidth = imageWidth > 0 ? imageWidth : 640;
        this.imageHeight = imageHeight > 0 ? imageHeight : 480;
        this.targetFps = targetFps > 0 ? targetFps : 30.0;
        this.durationSec = durationSec;
        this.feature = feature != null ? feature : WebcamFeature.AVERAGE_BRIGHTNESS;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.WEBCAM;
    }

    @Override
    public String getName() {
        return "Webcam " + feature.getDisplayName();
    }

    @Override
    public String getDeviceName() {
        return "Camera " + deviceIndex + " (" + imageWidth + "x" + imageHeight + ")";
    }

    @Override
    public double getSampleRate() {
        return targetFps;
    }

    @Override
    public String getUnit() {
        return feature.getUnit();
    }

    public WebcamFeature getFeature() {
        return feature;
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SensorDetector.detectWebcam();
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        captureThread = new Thread(() -> {
            OpenCVFrameGrabber grabber = null;
            Java2DFrameConverter converter = null;

            try {
                grabber = new OpenCVFrameGrabber(deviceIndex);
                grabber.setImageWidth(imageWidth);
                grabber.setImageHeight(imageHeight);
                grabber.setFrameRate(targetFps);

                activeGrabber = grabber;
                grabber.start();
                converter = new Java2DFrameConverter();

                if (statusListener != null) {
                    statusListener.onStatus("Webcam active (" + grabber.getImageWidth() + "x" + grabber.getImageHeight()
                            + " @ " + (int) targetFps + " FPS)...");
                }

                long startNano = System.nanoTime();
                long lastFrameNano = startNano;
                long frameIndex = 0;
                long maxFrames = (durationSec > 0) ? (long) (targetFps * durationSec) : Long.MAX_VALUE;
                long targetFrameIntervalMs = (long) (1000.0 / targetFps);

                while (running.get() && frameIndex < maxFrames) {
                    long loopStart = System.currentTimeMillis();

                    Frame frame = grabber.grab();
                    if (frame == null) {
                        continue;
                    }

                    long nowNano = System.nanoTime();
                    double elapsedSec = (nowNano - startNano) / 1_000_000_000.0;
                    double dtSec = (nowNano - lastFrameNano) / 1_000_000_000.0;
                    lastFrameNano = nowNano;

                    BufferedImage img = converter.getBufferedImage(frame);
                    if (img != null) {
                        // Dispatch preview image thumbnail
                        if (statusListener != null && frameIndex % 2 == 0) {
                            try {
                                Image fxImg = SwingFXUtils.toFXImage(img, null);
                                Platform.runLater(() -> statusListener.onFrameImage(fxImg));
                            } catch (Exception ignored) {
                            }
                        }

                        if (!paused.get()) {
                            double val = extractFeature(img, dtSec);
                            sampleListener.onSample(elapsedSec, val);
                            frameIndex++;
                        }
                    }

                    // Throttle to requested target FPS
                    long elapsedLoop = System.currentTimeMillis() - loopStart;
                    long sleepMs = targetFrameIntervalMs - elapsedLoop;
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    }
                }

                if (statusListener != null && running.get()) {
                    statusListener.onStatus("Webcam acquisition completed (" + frameIndex + " frames analyzed).");
                }

            } catch (Throwable t) {
                if (statusListener != null) {
                    statusListener.onError("Webcam acquisition error: " + t.getMessage());
                }
            } finally {
                if (grabber != null) {
                    try {
                        grabber.stop();
                        grabber.release();
                    } catch (Throwable ignored) {
                    }
                }
                if (converter != null) {
                    try {
                        converter.close();
                    } catch (Throwable ignored) {
                    }
                }
                activeGrabber = null;
                boolean wasRunning = running.getAndSet(false);
                if (statusListener != null && wasRunning) {
                    statusListener.onComplete();
                }
            }
        }, "Webcam-Real-Signal-Capture");

        captureThread.setDaemon(true);
        captureThread.start();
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
        if (activeGrabber != null) {
            try {
                activeGrabber.stop();
                activeGrabber.release();
            } catch (Throwable ignored) {
            }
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

    private double extractFeature(BufferedImage img, double dtSec) {
        if (feature == WebcamFeature.FRAME_RATE) {
            return dtSec > 0.0001 ? Math.min(120.0, 1.0 / dtSec) : targetFps;
        }

        int w = img.getWidth();
        int h = img.getHeight();
        long sum = 0;
        int step = Math.max(1, (w * h) / 10000); // Subsample large frames for speed
        int sampleCount = 0;

        for (int y = 0; y < h; y += (int) Math.sqrt(step)) {
            for (int x = 0; x < w; x += (int) Math.sqrt(step)) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                switch (feature) {
                    case AVERAGE_BRIGHTNESS -> sum += (long) (0.299 * r + 0.587 * g + 0.114 * b);
                    case RED_AVERAGE -> sum += r;
                    case GREEN_AVERAGE -> sum += g;
                    case BLUE_AVERAGE -> sum += b;
                    default -> sum += (r + g + b) / 3;
                }
                sampleCount++;
            }
        }

        return sampleCount > 0 ? (double) sum / sampleCount : 0.0;
    }
}
