package ui.editor.signalTab.actuators;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.real.AudioDenoiseFilter;
import ui.editor.signalTab.real.SignalBuffer;

/**
 * High-performance audio output and real-time physical voice-coil/speaker actuator engine.
 * Features automatic peak normalization, noise-free interpolation resampling, and real-time DSP cleaning.
 */
public final class AudioActuatorOutput {

    public enum DeliveryMode {
        LIVE_MIC_PASSTHROUGH,
        SIGNAL_PLAYBACK,
        SYNTHETIC_TONE
    }

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final AtomicReference<DeliveryMode> mode = new AtomicReference<>(DeliveryMode.LIVE_MIC_PASSTHROUGH);

    private final SignalBuffer buffer = new SignalBuffer(1_000_000);
    private SourceDataLine speakerLine;
    private TargetDataLine micLine;

    private String targetSpeakerDevice = "Default Speaker Output";
    private String targetMicDevice = "Default Microphone";
    private int sampleRate = 44100;
    private double volumeGain = 1.0;
    private boolean loopPlayback = true;

    private Signal currentSignal;
    private Thread deliveryThread;

    public AudioActuatorOutput() {
    }

    public void setDeliveryMode(DeliveryMode newMode) {
        this.mode.set(newMode);
    }

    public DeliveryMode getDeliveryMode() {
        return mode.get();
    }

    public void setTargetSpeakerDevice(String device) {
        this.targetSpeakerDevice = device;
    }

    public void setTargetMicDevice(String device) {
        this.targetMicDevice = device;
    }

    public void setSampleRate(int rate) {
        this.sampleRate = rate;
    }

    public int getSampleRate() {
        return sampleRate;
    }

    public void setVolumeGain(double gain) {
        this.volumeGain = Math.max(0.0, Math.min(5.0, gain));
    }

    public double getVolumeGain() {
        return volumeGain;
    }

    public void setLoopPlayback(boolean loop) {
        this.loopPlayback = loop;
    }

    public boolean isLoopPlayback() {
        return loopPlayback;
    }

    public void setSignalToDeliver(Signal signal) {
        this.currentSignal = signal;
        if (signal != null && signal.sampleRate() > 0) {
            this.sampleRate = (int) Math.round(signal.sampleRate());
        }
    }

    public Signal getCurrentSignal() {
        return currentSignal;
    }

    public SignalBuffer getBuffer() {
        return buffer;
    }

    public synchronized void start() throws Exception {
        if (running.get()) {
            return;
        }

        buffer.clear();
        running.set(true);
        paused.set(false);

        float targetAudioRate = (mode.get() == DeliveryMode.SIGNAL_PLAYBACK)
                ? 44100.0f
                : (float) sampleRate;

        AudioFormat speakerFormat = findSupportedSpeakerFormat(targetAudioRate);
        if (speakerFormat == null) {
            speakerFormat = new AudioFormat(44100.0f, 16, 1, true, false);
        }

        speakerLine = openSpeakerLine(targetSpeakerDevice, speakerFormat);
        speakerLine.open(speakerFormat, 16384);
        speakerLine.start();

        final AudioFormat actualSpeakerFormat = speakerFormat;

        if (mode.get() == DeliveryMode.LIVE_MIC_PASSTHROUGH) {
            AudioFormat micFormat = findSupportedMicFormat(actualSpeakerFormat.getSampleRate());
            if (micFormat == null) {
                micFormat = actualSpeakerFormat;
            }
            micLine = openMicLine(targetMicDevice, micFormat);
            micLine.open(micFormat, 4096);
            micLine.start();
        }

        deliveryThread = new Thread(() -> runDeliveryLoop(actualSpeakerFormat), "DeliverReal-AudioThread");
        deliveryThread.setDaemon(true);
        deliveryThread.setPriority(Thread.MAX_PRIORITY);
        deliveryThread.start();
    }

    private void runDeliveryLoop(AudioFormat speakerFormat) {
        byte[] audioBuffer = new byte[1024];
        float outputSampleRate = speakerFormat.getSampleRate();
        AudioDenoiseFilter denoiser = new AudioDenoiseFilter();

        if (mode.get() == DeliveryMode.LIVE_MIC_PASSTHROUGH) {
            // Live Mic -> Clean Passthrough Loopback to Speaker
            while (running.get()) {
                if (paused.get()) {
                    try {
                        Thread.sleep(15);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                    continue;
                }

                if (micLine == null || !micLine.isOpen()) {
                    break;
                }

                int read = micLine.read(audioBuffer, 0, audioBuffer.length);
                if (read > 0) {
                    int sampleCount = read / 2;
                    double[] chunk = new double[sampleCount];

                    for (int i = 0; i < sampleCount; i++) {
                        short rawSample = (short) (((audioBuffer[2 * i + 1] & 0xFF) << 8) | (audioBuffer[2 * i] & 0xFF));
                        double valMv = (rawSample / 32768.0) * 1000.0;

                        // Apply DSP noise filter
                        valMv = denoiser.processSample(valMv, outputSampleRate);

                        // Scale cleanly to 16-bit PCM
                        double scaled = (valMv / 1000.0) * volumeGain;
                        scaled = Math.max(-0.98, Math.min(0.98, scaled));

                        short outSample = (short) (scaled * 32767.0);
                        audioBuffer[2 * i] = (byte) (outSample & 0xFF);
                        audioBuffer[2 * i + 1] = (byte) ((outSample >> 8) & 0xFF);

                        chunk[i] = valMv * volumeGain;
                    }

                    buffer.append(chunk, chunk.length);

                    if (speakerLine != null && speakerLine.isOpen()) {
                        speakerLine.write(audioBuffer, 0, read);
                    }
                }
            }
        } else if (mode.get() == DeliveryMode.SIGNAL_PLAYBACK) {
            // Clean Signal Playback from Registry with proper normalization
            if (currentSignal == null || currentSignal.length() == 0) {
                running.set(false);
                return;
            }

            double[] srcSamples = currentSignal.samples();
            double srcRate = currentSignal.sampleRate() > 0 ? currentSignal.sampleRate() : outputSampleRate;
            double resampleRatio = srcRate / (double) outputSampleRate;

            // Compute peak amplitude & RMS so isolated mic start/stop clicks don't mute speech
            double maxAbs = 0.0;
            double sumSq = 0.0;
            for (double s : srcSamples) {
                double a = Math.abs(s);
                if (a > maxAbs) maxAbs = a;
                sumSq += s * s;
            }
            double rms = Math.sqrt(sumSq / srcSamples.length);
            double normScale = maxAbs;
            if (rms > 1e-4 && maxAbs > rms * 12.0) {
                normScale = rms * 8.0;
            }
            if (normScale <= 0.0) normScale = 1000.0;

            double srcPos = 0.0;
            int bufferChunkSize = 512;

            while (running.get()) {
                if (paused.get()) {
                    try {
                        Thread.sleep(15);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                    continue;
                }

                double[] chunk = new double[bufferChunkSize];
                byte[] byteBuf = new byte[bufferChunkSize * 2];
                int generated = 0;

                for (int i = 0; i < bufferChunkSize; i++) {
                    if (srcPos >= srcSamples.length) {
                        if (loopPlayback) {
                            srcPos = 0.0;
                        } else {
                            break;
                        }
                    }

                    // Linear interpolation resampling for clean pitch accuracy
                    int idx0 = (int) srcPos;
                    int idx1 = Math.min(srcSamples.length - 1, idx0 + 1);
                    double frac = srcPos - idx0;
                    double val = (1.0 - frac) * srcSamples[idx0] + frac * srcSamples[idx1];

                    // Noise-free linear scaling without square-wave clipping
                    double norm = (val / normScale) * 0.95 * volumeGain;
                    norm = Math.max(-0.99, Math.min(0.99, norm));
                    short s = (short) (norm * 32767.0);

                    byteBuf[2 * i] = (byte) (s & 0xFF);
                    byteBuf[2 * i + 1] = (byte) ((s >> 8) & 0xFF);
                    chunk[i] = val * volumeGain;

                    srcPos += resampleRatio;
                    generated++;
                }

                if (generated == 0) {
                    break;
                }

                buffer.append(chunk, generated);

                if (speakerLine != null && speakerLine.isOpen()) {
                    speakerLine.write(byteBuf, 0, generated * 2);
                }
            }
        }

        stop();
    }

    private static AudioFormat findSupportedSpeakerFormat(float preferredRate) {
        float[] candidates = new float[]{preferredRate, 44100.0f, 48000.0f, 16000.0f, 8000.0f};
        for (float rate : candidates) {
            AudioFormat fmt = new AudioFormat(rate, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
            if (AudioSystem.isLineSupported(info)) {
                return fmt;
            }
        }
        return null;
    }

    private static AudioFormat findSupportedMicFormat(float preferredRate) {
        float[] candidates = new float[]{preferredRate, 44100.0f, 48000.0f, 16000.0f, 8000.0f};
        for (float rate : candidates) {
            AudioFormat fmt = new AudioFormat(rate, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
            if (AudioSystem.isLineSupported(info)) {
                return fmt;
            }
        }
        return null;
    }

    private SourceDataLine openSpeakerLine(String targetDevice, AudioFormat format) throws Exception {
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);

        if (targetDevice != null && !targetDevice.equalsIgnoreCase("Default Speaker Output")) {
            for (Mixer.Info mInfo : AudioSystem.getMixerInfo()) {
                if (mInfo.getName().equalsIgnoreCase(targetDevice)) {
                    Mixer mixer = AudioSystem.getMixer(mInfo);
                    if (mixer.isLineSupported(info)) {
                        return (SourceDataLine) mixer.getLine(info);
                    }
                }
            }
        }

        return (SourceDataLine) AudioSystem.getLine(info);
    }

    private TargetDataLine openMicLine(String targetDevice, AudioFormat format) throws Exception {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        if (targetDevice != null && !targetDevice.equalsIgnoreCase("Default Microphone")) {
            for (Mixer.Info mInfo : AudioSystem.getMixerInfo()) {
                if (mInfo.getName().equalsIgnoreCase(targetDevice)) {
                    Mixer mixer = AudioSystem.getMixer(mInfo);
                    if (mixer.isLineSupported(info)) {
                        return (TargetDataLine) mixer.getLine(info);
                    }
                }
            }
        }

        return (TargetDataLine) AudioSystem.getLine(info);
    }

    public synchronized void pause() {
        paused.set(true);
    }

    public synchronized void resume() {
        paused.set(false);
    }

    public synchronized void stop() {
        running.set(false);
        if (micLine != null) {
            try {
                micLine.stop();
                micLine.close();
            } catch (Exception ignored) {
            }
            micLine = null;
        }
        if (speakerLine != null) {
            try {
                speakerLine.stop();
                speakerLine.flush();
                speakerLine.close();
            } catch (Exception ignored) {
            }
            speakerLine = null;
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    public boolean isPaused() {
        return paused.get();
    }
}
