package ui.editor.signalTab.generators;

/**
 * Top-level Noise options available for waveform synthesis.
 * Positioned alongside {@link SignalType} so any waveform can be paired with any noise profile.
 */
public enum NoiseOption {
    NONE("None (Clean Waveform)"),
    GAUSSIAN("Gaussian (White Noise)"),
    UNIFORM("Uniform (Random Noise)"),
    SENSOR_DRIFT("Sensor Drift (Pink / AR-1)"),
    HIGH_FREQUENCY("High Frequency Noise");

    private final String displayName;

    NoiseOption(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static NoiseOption fromDisplayName(String text) {
        if (text == null) return NONE;
        for (NoiseOption opt : values()) {
            if (opt.displayName.equalsIgnoreCase(text.trim()) || opt.name().equalsIgnoreCase(text.trim())) {
                return opt;
            }
        }
        String lower = text.trim().toLowerCase();
        if (lower.contains("gauss") || lower.contains("white")) return GAUSSIAN;
        if (lower.contains("uniform") || lower.contains("random")) return UNIFORM;
        if (lower.contains("drift") || lower.contains("pink")) return SENSOR_DRIFT;
        if (lower.contains("high") || lower.contains("freq")) return HIGH_FREQUENCY;
        return NONE;
    }
}
