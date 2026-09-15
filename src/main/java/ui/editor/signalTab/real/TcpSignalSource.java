package ui.editor.signalTab.real;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Network sensor source receiving streaming numerical values over a TCP/IP socket connection.
 */
public final class TcpSignalSource implements RealSignalSource {

    private final String host;
    private final int port;
    private final int timeoutMs;
    private final double sampleRate;
    private final String unit;
    private final double durationSec;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);

    private Socket activeSocket;
    private Thread captureThread;

    public TcpSignalSource() {
        this("127.0.0.1", 5000, 3000, 50.0, "val", 0.0);
    }

    public TcpSignalSource(String host, int port, int timeoutMs, double sampleRate, String unit, double durationSec) {
        this.host = (host != null && !host.isBlank()) ? host.trim() : "127.0.0.1";
        this.port = (port > 0 && port <= 65535) ? port : 5000;
        this.timeoutMs = timeoutMs > 0 ? timeoutMs : 3000;
        this.sampleRate = sampleRate > 0 ? sampleRate : 50.0;
        this.unit = (unit != null && !unit.isBlank()) ? unit : "val";
        this.durationSec = durationSec;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.TCP_IP;
    }

    @Override
    public String getName() {
        return "TCP/IP Stream (" + host + ":" + port + ")";
    }

    @Override
    public String getDeviceName() {
        return host + ":" + port;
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
        return SourceAvailability.available("Network stack ready to connect to " + host + ":" + port, java.util.List.of("TCP/IP Client"));
    }

    @Override
    public void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            activeSocket = socket;
        } catch (Exception ex) {
            running.set(false);
            String err = "Cannot connect to " + host + ":" + port + " (" + ex.getMessage() + ")";
            if (statusListener != null) {
                statusListener.onError(err);
            }
            throw new IllegalStateException(err, ex);
        }

        if (statusListener != null) {
            statusListener.onStatus("Connected to " + host + ":" + port + ". Reading incoming stream...");
        }

        captureThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                long startNano = System.nanoTime();
                long sampleCount = 0;
                String line;

                while (running.get() && (line = reader.readLine()) != null) {
                    if (paused.get()) continue;

                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;

                    String[] tokens = line.split("[,;\\t ]+");
                    try {
                        double val = Double.parseDouble(tokens[0].trim());
                        double elapsedSec = (System.nanoTime() - startNano) / 1_000_000_000.0;
                        sampleListener.onSample(elapsedSec, val);
                        sampleCount++;

                        if (durationSec > 0 && elapsedSec >= durationSec) {
                            break;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }

                if (statusListener != null && running.get()) {
                    statusListener.onStatus("TCP stream completed (" + sampleCount + " samples).");
                }

            } catch (Exception ex) {
                if (statusListener != null && running.get()) {
                    statusListener.onError("TCP stream disconnected: " + ex.getMessage());
                }
            } finally {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
                activeSocket = null;
                boolean wasRunning = running.getAndSet(false);
                if (statusListener != null && wasRunning) {
                    statusListener.onComplete();
                }
            }
        }, "Tcp-Real-Signal-Capture");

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
        if (activeSocket != null && !activeSocket.isClosed()) {
            try {
                activeSocket.close();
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
}
