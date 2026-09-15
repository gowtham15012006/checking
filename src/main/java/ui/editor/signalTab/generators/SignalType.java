package ui.editor.signalTab.generators;

/**
 * Supported pure signal types for artificial signal synthesis.
 * Periodic waveforms are configured via {@link WaveOption}, noise via {@link NoiseOption},
 * mathematical formulas via {@link CustomOption}, and CSV files via {@link CsvOption}.
 */
public enum SignalType {
    STEP("Step Signal"),
    RAMP("Ramp Signal"),
    CONSTANT("Constant Signal"),
    PULSE("Pulse Signal"),
    EXPONENTIAL("Exponential Signal"),
    SINE("Sine Signal"),
    SQUARE("Square Signal"),
    CHIRP("Chirp Signal");

    private final String displayName;

    SignalType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static SignalType fromDisplayName(String text) {
        if (text == null) return STEP;
        for (SignalType type : values()) {
            if (type.displayName.equalsIgnoreCase(text.trim()) || type.name().equalsIgnoreCase(text.trim())) {
                return type;
            }
        }
        String lower = text.trim().toLowerCase();
        if (lower.contains("sine")) return SINE;
        if (lower.contains("square")) return SQUARE;
        if (lower.contains("chirp")) return CHIRP;
        if (lower.contains("ramp")) return RAMP;
        if (lower.contains("const") || lower.contains("dc")) return CONSTANT;
        if (lower.contains("pulse") || lower.contains("impulse")) return PULSE;
        if (lower.contains("exp")) return EXPONENTIAL;
        return STEP;
    }
}
