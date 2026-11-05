package ui.editor.signalTab.real;

import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

import ui.editor.signalTab.nativebridge.NativeSignalBridge;

/**
 * Temperature Signal Source implementing simulated thermal zone driver:
 * Microsoft SimSensor: Windows Driver sample thermal zone simulation with ambient heat dissipation,
 * thermal capacity/inertia, and passive/active cooling trip points.
 */
public class TemperatureSignalSource implements RealSignalSource {

    public enum SensorModel {
        SIMSENSOR_THERMAL_ZONE("SimSensor (Windows Thermal Zone Model)", "Thermal Zone");

        private final String displayName;
        private final String deviceTag;

        SensorModel(String displayName, String deviceTag) {
            this.displayName = displayName;
            this.deviceTag = deviceTag;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDeviceTag() {
            return deviceTag;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public enum TemperatureUnit {
        CELSIUS("°C", 1.0, 0.0),
        FAHRENHEIT("°F", 1.8, 32.0),
        KELVIN("K", 1.0, 273.15),
        DECI_KELVIN("dK", 10.0, 2731.5); // ACPI 0.1K standard

        private final String symbol;
        private final double scale;
        private final double offset;

        TemperatureUnit(String symbol, double scale, double offset) {
            this.symbol = symbol;
            this.scale = scale;
            this.offset = offset;
        }

        public String getSymbol() {
            return symbol;
        }

        public double fromCelsius(double tempC) {
            if (this == FAHRENHEIT) {
                return (tempC * 1.8) + 32.0;
            } else if (this == KELVIN) {
                return tempC + 273.15;
            } else if (this == DECI_KELVIN) {
                return Math.round((tempC + 273.15) * 10.0);
            }
            return tempC;
        }
    }

    private final SensorModel model;
    private final TemperatureUnit unit;
    private final double sampleRate;
    private final double durationSec;

    // SimSensor Thermal Parameters
    private volatile double ambientTempC;
    private volatile double heatLoadWatts;
    private volatile double thermalResistance; // Rth (°C/W)
    private volatile double thermalCapacity;   // Cth (J/°C)
    private volatile double passiveTripC = 55.0;
    private volatile double activeTripC = 70.0;
    private volatile double hotTripC = 85.0;
    private volatile boolean fanActive = false;
    private volatile boolean throttled = false;
    private volatile boolean hotAlert = false;

    // Runtime state
    private volatile double currentTempC;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private Thread workerThread;
    private final Random random = new Random(42);

    public TemperatureSignalSource() {
        this(SensorModel.SIMSENSOR_THERMAL_ZONE, 25.0, 15.0, 10.0, TemperatureUnit.CELSIUS, 0.0);
    }

    public TemperatureSignalSource(SensorModel model,
                                   double ambientTempC,
                                   double heatLoadWatts,
                                   double sampleRate,
                                   TemperatureUnit unit,
                                   double durationSec) {
        this.model = (model != null) ? model : SensorModel.SIMSENSOR_THERMAL_ZONE;
        this.ambientTempC = ambientTempC;
        this.heatLoadWatts = heatLoadWatts;
        this.sampleRate = sampleRate > 0 ? sampleRate : 10.0;
        this.unit = (unit != null) ? unit : TemperatureUnit.CELSIUS;
        this.durationSec = durationSec;

        this.currentTempC = ambientTempC;
        this.thermalResistance = 2.2;
        this.thermalCapacity = 45.0;
    }

    @Override
    public RealSourceType getSourceType() {
        return RealSourceType.TEMPERATURE_SENSOR;
    }

    @Override
    public String getName() {
        return (model == SensorModel.SIMSENSOR_THERMAL_ZONE)
                ? "SimSensor Thermal Zone"
                : "TI TMP116 Digital Temp";
    }

    @Override
    public String getDeviceName() {
        return model.getDisplayName() + " [" + model.getDeviceTag() + "]";
    }

    @Override
    public double getSampleRate() {
        return sampleRate;
    }

    @Override
    public String getUnit() {
        return unit.getSymbol();
    }

    @Override
    public SourceAvailability checkAvailability() {
        return SourceAvailability.available(
                "Temperature Sensor Driver Ready: " + model.getDisplayName(),
                java.util.List.of("SimSensor (Windows Thermal Model)")
        );
    }

    @Override
    public synchronized void start(SampleListener sampleListener, StatusListener statusListener) throws Exception {
        if (running.getAndSet(true)) {
            return;
        }
        paused.set(false);

        if (statusListener != null) {
            statusListener.onStatus("Initializing " + getName() + " at " + sampleRate + " Hz (" + unit.getSymbol() + ")...");
        }

        workerThread = new Thread(() -> runAcquisitionLoop(sampleListener, statusListener), "TempSensor-Worker");
        workerThread.setDaemon(true);
        workerThread.start();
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
    public synchronized void stop() {
        if (!running.getAndSet(false)) {
            return;
        }
        paused.set(false);
        if (workerThread != null) {
            workerThread.interrupt();
            try {
                workerThread.join(800);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            workerThread = null;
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

    private void runAcquisitionLoop(SampleListener sampleListener, StatusListener statusListener) {
        long intervalMs = (long) (1000.0 / sampleRate);
        if (intervalMs < 2) intervalMs = 2;
        double dt = 1.0 / sampleRate;

        long sampleCount = 0;
        long maxSamples = (durationSec > 0) ? (long) Math.ceil(sampleRate * durationSec) : Long.MAX_VALUE;

        try {
            while (running.get() && sampleCount < maxSamples) {
                if (paused.get()) {
                    Thread.sleep(20);
                    continue;
                }

                double elapsedSec = sampleCount / sampleRate;

                // Evolve SimSensor thermal zone physics
                double sampleTempC = stepSimSensorThermal(dt);

                double outputVal = unit.fromCelsius(sampleTempC);

                if (sampleListener != null) {
                    sampleListener.onSample(elapsedSec, outputVal);
                }

                // Notify normalized thermal level (0.0 at ambient, 1.0 at 100°C)
                if (statusListener != null) {
                    double normLevel = Math.max(0.0, Math.min(1.0, (sampleTempC - ambientTempC) / (100.0 - ambientTempC)));
                    statusListener.onLevel(normLevel);

                    if (sampleCount % (long) Math.max(1, sampleRate) == 0) {
                        String stateInfo = buildStatusString(sampleTempC);
                        statusListener.onStatus(stateInfo);
                    }
                }

                sampleCount++;
                try {
                    Thread.sleep(intervalMs);
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            if (statusListener != null && durationSec > 0) {
                statusListener.onStatus("Temperature acquisition completed (" + sampleCount + " samples).");
            }
        } catch (Throwable ex) {
            if (statusListener != null) {
                statusListener.onError("Temperature sensor error: " + ex.getMessage());
            }
        } finally {
            running.set(false);
            if (statusListener != null) {
                statusListener.onComplete();
            }
        }
    }

    public void evaluateTripPoints() {
        if (currentTempC >= activeTripC) {
            fanActive = true;
        } else if (currentTempC < activeTripC - 4.0) {
            fanActive = false;
        }

        if (currentTempC >= passiveTripC) {
            throttled = true;
        } else if (currentTempC < passiveTripC - 3.0) {
            throttled = false;
        }

        hotAlert = (currentTempC >= hotTripC);
    }

    private double stepSimSensorThermal(double dt) {
        // Evaluate trip points before calculating next physical thermal state
        evaluateTripPoints();

        // Call native C++ thermal simulation engine if available, or fallback to Java math
        currentTempC = NativeSignalBridge.stepSimSensor(
                currentTempC,
                ambientTempC,
                heatLoadWatts,
                thermalResistance,
                thermalCapacity,
                dt,
                fanActive,
                throttled
        );

        // Add physical thermal noise
        double noise = random.nextGaussian() * 0.05;
        return currentTempC + noise;
    }

    private String buildStatusString(double currentSampleC) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Temp: %.2f %s", unit.fromCelsius(currentSampleC), unit.getSymbol()));
        if (fanActive) sb.append(" [FAN ACTIVE]");
        if (throttled) sb.append(" [THROTTLED]");
        if (hotAlert) sb.append(" [HOT / CRITICAL]");
        sb.append(String.format(" (ACPI: %d dK)", Math.round((currentSampleC + 273.15) * 10.0)));
        return sb.toString();
    }

    // Configuration setters & getters
    public SensorModel getModel() { return model; }
    public double getCurrentTempC() { return currentTempC; }
    public void setCurrentTempC(double tempC) {
        this.currentTempC = tempC;
        evaluateTripPoints();
    }
    public void setHeatLoadWatts(double watts) { this.heatLoadWatts = watts; }
    public double getHeatLoadWatts() { return heatLoadWatts; }
    public void setAmbientTempC(double ambientC) { this.ambientTempC = ambientC; }
    public double getAmbientTempC() { return ambientTempC; }
    public void setPassiveTripC(double tempC) {
        this.passiveTripC = tempC;
        evaluateTripPoints();
    }
    public double getPassiveTripC() { return passiveTripC; }
    public void setActiveTripC(double tempC) {
        this.activeTripC = tempC;
        evaluateTripPoints();
    }
    public double getActiveTripC() { return activeTripC; }
    public void setHotTripC(double tempC) {
        this.hotTripC = tempC;
        evaluateTripPoints();
    }
    public double getHotTripC() { return hotTripC; }
    public boolean isFanActive() { return fanActive; }
    public boolean isThrottled() { return throttled; }
    public boolean isHotAlert() { return hotAlert; }
}
