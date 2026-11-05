package ui.editor.signalTab.real;

import java.util.concurrent.atomic.AtomicBoolean;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/**
 * Real acoustic and vibration signal source utilizing host audio capture hardware.
 * Features built-in real-time noise reduction, DC blocking, and 80Hz rumble removal.
 */
public final class MicrophoneSignalSource implements RealSignalSource {

    private final String deviceName;
    private final double targetRate;
    private final int channels;
    private final int bufferSize;
    private final double durationSec;
    private boolean denoiseEnabled = true;

    private volatile double actualSampleRate;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    private TargetDataLine activeLine;
    private Thread captureThread;

    public MicrophoneSignalSource() {
        this("Default Microphone", 16000.0, 1, 2048, 0.0);
    }

    public MicrophoneSignalSource(String deviceName, double targetRate, int channels, int bufferSize, double durationSec) {
        this.deviceName = (deviceName != null && !deviceName.isBlank()) ? deviceName : "Default Microphone";
        this.targetRate = targetRate > 0 ? targetRate : 16000.0;
        this.actualSampleRate = this.targetRate;
        this.channels = (channels == 2) ? 2 : 1;
        this.bufferSize = Math.max(512, bufferSize);
        this.durationSec = durationSec;
    }

    public void setDenoiseEnabled(boolean enabled) {
        this.denoiseEnabled = enabled;
    }

    public boolean isDenoiseEnabled() {
        return denoiseEnabled;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.MICROPHONE;
    }

    @Override
    public String getName() {
        return "Microphone Acoustic / Vibration";
    }

    @Override
    public String getDeviceName() {
        return deviceName;
    }

    @Override
    public double getSampleRate() {
        return actualSampleRate > 0 ? actualSampleRate : targetRate;
    }

    @Override
    public String getUnit() {
        return "mV";
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SensorDetector.detectMicrophones();
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        captureThread = new Thread(() -> {
            TargetDataLine line = null;
            try {
                AudioFormat format = findSupportedFormat((float) targetRate, channels);
                if (format == null) {
                    running.set(false);
                    if (statusListener != null) {
                        statusListener.onError("No compatible microphone audio line format supported on this system.");
                    }
                    return;
                }

                actualSampleRate = format.getSampleRate();
                line = openTargetLine(deviceName, format);
                activeLine = line;
                line.open(format, bufferSize * 2);
                line.start();

                if (statusListener != null) {
                    statusListener.onStatus("Recording from " + deviceName + " @ " + (int) actualSampleRate + " Hz...");
                }

                AudioDenoiseFilter denoiser = new AudioDenoiseFilter();
                byte[] rawBuffer = new byte[bufferSize];
                long sampleIndex = 0;
                long maxSamplesToRead = (durationSec > 0) ? (long) (actualSampleRate * durationSec) : Long.MAX_VALUE;

                while (running.get() && sampleIndex < maxSamplesToRead) {
                    int bytesRead = line.read(rawBuffer, 0, rawBuffer.length);
                    if (bytesRead <= 0) continue;

                    // Calculate VU level for meter
                    if (statusListener != null) {
                        double rms = calculateChunkRms(rawBuffer, bytesRead);
                        statusListener.onLevel(Math.min(1.0, rms * 4.0));
                    }

                    if (paused.get()) {
                        continue; // Skip appending while paused
                    }

                    int bytesPerSample = 2 * channels;
                    int samplesInChunk = bytesRead / bytesPerSample;

                    for (int i = 0; i < samplesInChunk && sampleIndex < maxSamplesToRead; i++) {
                        int byteIdx = i * bytesPerSample;
                        short pcmLeft = (short) (((rawBuffer[byteIdx + 1] & 0xFF) << 8) | (rawBuffer[byteIdx] & 0xFF));
                        double valMv = (pcmLeft / 32768.0) * 1000.0;

                        if (channels == 2) {
                            short pcmRight = (short) (((rawBuffer[byteIdx + 3] & 0xFF) << 8) | (rawBuffer[byteIdx + 2] & 0xFF));
                            double valRightMv = (pcmRight / 32768.0) * 1000.0;
                            valMv = (valMv + valRightMv) * 0.5;
                        }

                        // Apply real-time speech noise reduction and DC blocker
                        if (denoiseEnabled) {
                            valMv = denoiser.processSample(valMv, actualSampleRate);
                        }

                        double t = sampleIndex / actualSampleRate;
                        sampleListener.onSample(t, valMv);
                        sampleIndex++;
                    }
                }

                if (statusListener != null && running.get()) {
                    statusListener.onStatus("Capture completed (" + sampleIndex + " samples acquired).");
                }

            } catch (Exception ex) {
                if (statusListener != null) {
                    statusListener.onError("Microphone error: " + ex.getMessage());
                }
            } finally {
                if (line != null && line.isOpen()) {
                    try {
                        line.stop();
                        line.close();
                    } catch (Exception ignored) {
                    }
                }
                activeLine = null;
                boolean wasRunning = running.getAndSet(false);
                if (statusListener != null) {
                    statusListener.onLevel(0.0);
                    if (wasRunning) {
                        statusListener.onComplete();
                    }
                }
            }
        }, "Mic-Real-Signal-Capture");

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
        if (activeLine != null && activeLine.isOpen()) {
            try {
                activeLine.stop();
                activeLine.close();
            } catch (Exception ignored) {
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

    private static TargetDataLine openTargetLine(String preferredDevice, AudioFormat format) throws Exception {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        if (preferredDevice != null && !preferredDevice.equalsIgnoreCase("Default Microphone")) {
            for (Mixer.Info mInfo : AudioSystem.getMixerInfo()) {
                if (mInfo.getName().equalsIgnoreCase(preferredDevice)) {
                    Mixer mixer = AudioSystem.getMixer(mInfo);
                    if (mixer.isLineSupported(info)) {
                        return (TargetDataLine) mixer.getLine(info);
                    }
                }
            }
        }

        return (TargetDataLine) AudioSystem.getLine(info);
    }

    private static AudioFormat findSupportedFormat(float preferredRate, int channels) {
        float[] candidates = new float[]{preferredRate, 44100.0f, 48000.0f, 16000.0f, 8000.0f};
        for (float rate : candidates) {
            AudioFormat fmt = new AudioFormat(rate, 16, channels, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
            if (AudioSystem.isLineSupported(info)) {
                return fmt;
            }
        }
        return null;
    }

    private static double calculateChunkRms(byte[] buffer, int bytesRead) {
        long sumSq = 0;
        int count = 0;
        for (int i = 0; i < bytesRead - 1; i += 2) {
            short s = (short) (((buffer[i + 1] & 0xFF) << 8) | (buffer[i] & 0xFF));
            sumSq += (long) s * s;
            count++;
        }
        return (count > 0) ? Math.sqrt((double) sumSq / count) / 32768.0 : 0.0;
    }
}
