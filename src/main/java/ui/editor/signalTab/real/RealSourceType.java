package ui.editor.signalTab.real;

/**
 * Enumerates all supported physical hardware, system input, and recorded sources
 * available within the Feed Real ingestion module.
 */
public enum RealSourceType {
    MICROPHONE("Microphone", "Acoustic & Vibration", 8000.0, "mV", "🎤"),
    WEBCAM("Webcam", "Optical / Visual", 30.0, "level", "📷"),
    KEYBOARD("Keyboard", "Human Interface", 100.0, "state", "⌨"),
    MOUSE("Mouse", "Human Interface", 100.0, "px", "🖱"),
    TOUCHPAD("Touchpad", "Human Interface", 100.0, "delta", "👆"),
    AMBIENT_LIGHT("Ambient Light Sensor", "Environmental", 10.0, "lux", "💡"),
    ACCELEROMETER("Accelerometer", "Inertial", 50.0, "m/s²", "📐"),
    GYROSCOPE("Gyroscope", "Inertial", 50.0, "deg/s", "🔄"),
    MAGNETOMETER("Magnetometer", "Environmental", 20.0, "µT", "🧭"),
    SERIAL("External Serial Device", "Serial / COM Port", 100.0, "°C", "🔌"),
    TCP_IP("TCP/IP Device", "Network Stream", 50.0, "val", "🌐"),
    TEMPERATURE_SENSOR("Temperature Sensor", "Thermal / Environmental", 10.0, "°C", "🌡"),
    A2D_CONVERTER("A2D (ADC) Converter", "Custom Hardware / ADC", 50.0, "V", "🔌"),
    CSV_REPLAY("CSV / File Replay", "Recorded Feed", 100.0, "val", "📁");

    private final String displayName;
    private final String category;
    private final double defaultSampleRate;
    private final String defaultUnit;
    private final String iconGlyph;

    RealSourceType(String displayName, String category, double defaultSampleRate, String defaultUnit, String iconGlyph) {
        this.displayName = displayName;
        this.category = category;
        this.defaultSampleRate = defaultSampleRate;
        this.defaultUnit = defaultUnit;
        this.iconGlyph = iconGlyph;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCategory() {
        return category;
    }

    public double getDefaultSampleRate() {
        return defaultSampleRate;
    }

    public String getDefaultUnit() {
        return defaultUnit;
    }

    public String getIconGlyph() {
        return iconGlyph;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
