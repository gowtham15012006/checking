package ui.editor.signalTab.real;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fazecast.jSerialComm.SerialPort;

/**
 * Real external hardware sensor source communicating over serial / COM ports (Arduino, ESP32, Raspberry Pi).
 */
public final class SerialSignalSource implements RealSignalSource {

    private final String portName;
    private final int baudRate;
    private final int dataBits;
    private final int stopBits;
    private final int parity;
    private final int tokenIndex;
    private final double sampleRate;
    private final String unit;
    private final double durationSec;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    private SerialPort activePort;
    private Thread captureThread;

    public SerialSignalSource() {
        this("COM1", 9600, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY, 0, 50.0, "°C", 0.0);
    }

    public SerialSignalSource(String portName, int baudRate, int dataBits, int stopBits, int parity,
                              int tokenIndex, double sampleRate, String unit, double durationSec) {
        this.portName = (portName != null && !portName.isBlank()) ? portName : "COM1";
        this.baudRate = baudRate > 0 ? baudRate : 9600;
        this.dataBits = (dataBits >= 5 && dataBits <= 8) ? dataBits : 8;
        this.stopBits = stopBits;
        this.parity = parity;
        this.tokenIndex = Math.max(0, tokenIndex);
        this.sampleRate = sampleRate > 0 ? sampleRate : 50.0;
        this.unit = (unit != null && !unit.isBlank()) ? unit : "val";
        this.durationSec = durationSec;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.SERIAL;
    }

    @Override
    public String getName() {
        return "Serial / COM (" + portName + " @ " + baudRate + " baud)";
    }

    @Override
    public String getDeviceName() {
        return portName + " (" + baudRate + " bps)";
    }

    @Override
    public double getSampleRate() {
        return sampleRate;
    }

    @Override
    public String getUnit() {
        return unit;
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SensorDetector.detectSerialPorts();
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        // Normalize port name (e.g. "COM3 (USB-SERIAL)" -> "COM3")
        String purePortName = portName.split(" ")[0].trim();
        SerialPort port = SerialPort.getCommPort(purePortName);
        port.setBaudRate(baudRate);
        port.setNumDataBits(dataBits);
        port.setNumStopBits(stopBits);
        port.setParity(parity);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1000, 0);

        if (!port.openPort()) {
            running.set(false);
            String err = "Unable to open serial port " + purePortName + ". It may be in use by another program or unplugged.";
            if (statusListener != null) {
                statusListener.onError(err);
            }
            throw new IllegalStateException(err);
        }

        activePort = port;
        if (statusListener != null) {
            statusListener.onStatus("Serial port " + purePortName + " opened @ " + baudRate + " baud. Awaiting numerical data...");
        }

        captureThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(port.getInputStream(), StandardCharsets.UTF_8))) {
                long startNano = System.nanoTime();
                long sampleCount = 0;
                String line;

                while (running.get() && (line = reader.readLine()) != null) {
                    if (paused.get()) continue;

                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;

                    // Parse numerical values (handles single numbers or comma/tab delimited values)
                    String[] tokens = line.split("[,;\\t ]+");
                    int idx = Math.min(tokenIndex, tokens.length - 1);
                    try {
                        double val = Double.parseDouble(tokens[idx].trim());
                        double elapsedSec = (System.nanoTime() - startNano) / 1_000_000_000.0;
                        sampleListener.onSample(elapsedSec, val);
                        sampleCount++;

                        if (durationSec > 0 && elapsedSec >= durationSec) {
                            break;
                        }
                    } catch (NumberFormatException ignored) {
                        // Non-numeric line, continue listening
                    }
                }

                if (statusListener != null && running.get()) {
                    statusListener.onStatus("Serial acquisition completed (" + sampleCount + " samples).");
                }

            } catch (Exception ex) {
                if (statusListener != null && running.get()) {
                    statusListener.onError("Serial stream error: " + ex.getMessage());
                }
            } finally {
                if (port.isOpen()) {
                    port.closePort();
                }
                activePort = null;
                boolean wasRunning = running.getAndSet(false);
                if (statusListener != null && wasRunning) {
                    statusListener.onComplete();
                }
            }
        }, "Serial-Real-Signal-Capture");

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
        if (activePort != null && activePort.isOpen()) {
            activePort.closePort();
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
