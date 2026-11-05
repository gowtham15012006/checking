package ui.editor.signalTab.actuators;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fazecast.jSerialComm.SerialPort;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.real.SignalBuffer;

/**
 * Serial COM port actuator output driver for microcontrollers (Arduino, STM32, DACs, PWM motor drives).
 */
public final class SerialActuatorOutput {

    public enum SerialCommandFormat {
        CSV_VOLTAGE_LINE,
        RAW_BINARY_16BIT,
        JSON_PAYLOAD
    }

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final SignalBuffer buffer = new SignalBuffer(500_000);

    private String portName = "COM1";
    private int baudRate = 115200;
    private SerialPort activePort;
    private Signal signalToTransmit;
    private double transmitSampleRate = 100.0;
    private SerialCommandFormat format = SerialCommandFormat.CSV_VOLTAGE_LINE;
    private Thread workerThread;

    public SerialActuatorOutput() {
    }

    public void setPortName(String portName) {
        this.portName = portName;
    }

    public void setBaudRate(int baudRate) {
        this.baudRate = baudRate;
    }

    public void setSignalToTransmit(Signal signal) {
        this.signalToTransmit = signal;
        if (signal != null && signal.sampleRate() > 0) {
            this.transmitSampleRate = signal.sampleRate();
        }
    }

    public void setFormat(SerialCommandFormat format) {
        this.format = format;
    }

    public SignalBuffer getBuffer() {
        return buffer;
    }

    public synchronized void start() throws Exception {
        if (running.get()) return;

        buffer.clear();
        running.set(true);
        paused.set(false);

        activePort = SerialPort.getCommPort(portName);
        activePort.setBaudRate(baudRate);
        activePort.setNumDataBits(8);
        activePort.setNumStopBits(SerialPort.ONE_STOP_BIT);
        activePort.setParity(SerialPort.NO_PARITY);
        activePort.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, 1000);

        if (!activePort.openPort()) {
            running.set(false);
            throw new IllegalStateException("Failed to open Serial Port '" + portName + "'. Check connection.");
        }

        workerThread = new Thread(this::runTransmissionLoop, "DeliverReal-SerialThread");
        workerThread.setDaemon(true);
        workerThread.start();
    }

    private void runTransmissionLoop() {
        if (signalToTransmit == null || signalToTransmit.length() == 0) {
            running.set(false);
            return;
        }

        double[] samples = signalToTransmit.samples();
        long intervalNanos = (long) (1_000_000_000.0 / transmitSampleRate);

        for (int i = 0; i < samples.length && running.get(); i++) {
            while (paused.get() && running.get()) {
                try {
                    Thread.sleep(20);
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            long start = System.nanoTime();
            double val = samples[i];

            try {
                byte[] payload;
                if (format == SerialCommandFormat.CSV_VOLTAGE_LINE) {
                    payload = (String.format(Locale.ROOT, "%.4f\n", val)).getBytes(StandardCharsets.US_ASCII);
                } else if (format == SerialCommandFormat.RAW_BINARY_16BIT) {
                    short s = (short) Math.round(val);
                    payload = new byte[]{(byte) (s & 0xFF), (byte) ((s >> 8) & 0xFF)};
                } else {
                    payload = (String.format(Locale.ROOT, "{\"actuator\":\"val\",\"v\":%.4f}\n", val)).getBytes(StandardCharsets.UTF_8);
                }

                if (activePort != null && activePort.isOpen()) {
                    activePort.writeBytes(payload, payload.length);
                }
                buffer.append(val);
            } catch (Exception ex) {
                break;
            }

            long elapsed = System.nanoTime() - start;
            long sleepNanos = intervalNanos - elapsed;
            if (sleepNanos > 0) {
                try {
                    Thread.sleep(sleepNanos / 1_000_000, (int) (sleepNanos % 1_000_000));
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }

        stop();
    }

    public synchronized void pause() {
        paused.set(true);
    }

    public synchronized void resume() {
        paused.set(false);
    }

    public synchronized void stop() {
        running.set(false);
        if (activePort != null && activePort.isOpen()) {
            try {
                activePort.closePort();
            } catch (Exception ignored) {
            }
            activePort = null;
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    public boolean isPaused() {
        return paused.get();
    }
}
