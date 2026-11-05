package ui.editor.signalTab.actuators;

/**
 * Enumerates all supported physical hardware output destinations, audio actuators,
 * and plant drivers available within the Deliver Real ingestion and delivery module.
 */
public enum RealActuatorType {
    SPEAKER_PLAYBACK("Speaker / Audio DAC Output", "Acoustic & Voice-Coil Actuator", 44100.0, "mV", "🔊"),
    MIC_TO_SPEAKER_PASSTHROUGH("Live Mic-to-Speaker Passthrough", "Real-Time Hardware Loopback", 16000.0, "mV", "🎙➔🔊"),
    SERIAL_ACTUATOR("External Serial / COM DAC", "Hardware Microcontroller / Motor Drive", 100.0, "V", "🔌"),
    TCP_ACTUATOR("TCP/IP Network Plant Endpoint", "Remote Network Actuator Stream", 50.0, "val", "🌐"),
    PWM_MOTOR_DRIVE("DC Motor / PWM Actuator", "Electromechanical Plant Drive", 1000.0, "RPM", "⚙"),
    CSV_ACTUATOR_STREAM("CSV / File Drive Stream", "Recorded Actuator Drive Output", 100.0, "val", "📁");

    private final String displayName;
    private final String category;
    private final double defaultSampleRate;
    private final String defaultUnit;
    private final String iconGlyph;

    RealActuatorType(String displayName, String category, double defaultSampleRate, String defaultUnit, String iconGlyph) {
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
