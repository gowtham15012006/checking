package ui.editor.signalTab.generators;

/**
 * Top-level Wave options available for waveform synthesis.
 * Can be used alongside {@link SignalType} and {@link NoiseOption} to superimpose
 * secondary waveforms (harmonics, dual-tone, ripples, or interference waves).
 */
public enum WaveOption {
    NONE("None (Base Signal Only)"),
    SINE("Sine Wave"),
    SQUARE("Square Wave"),
    TRIANGLE("Triangle Wave"),
    SAWTOOTH("Sawtooth Wave"),
    COSINE("Cosine Wave"),
    CHIRP("Chirp (Frequency Sweep)");

    private final String displayName;

    WaveOption(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static WaveOption fromDisplayName(String text) {
        if (text == null) return NONE;
        for (WaveOption opt : values()) {
            if (opt.displayName.equalsIgnoreCase(text.trim()) || opt.name().equalsIgnoreCase(text.trim())) {
                return opt;
            }
        }
        String lower = text.trim().toLowerCase();
        if (lower.contains("sine")) return SINE;
        if (lower.contains("square")) return SQUARE;
        if (lower.contains("triangle")) return TRIANGLE;
        if (lower.contains("sawtooth") || lower.contains("saw")) return SAWTOOTH;
        if (lower.contains("cosine") || lower.contains("cos")) return COSINE;
        if (lower.contains("chirp") || lower.contains("sweep")) return CHIRP;
        return NONE;
    }
}
