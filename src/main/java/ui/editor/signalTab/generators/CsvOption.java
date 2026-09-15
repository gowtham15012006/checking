package ui.editor.signalTab.generators;

/**
 * Top-level CSV/File option available for signal replay or CSV superposition.
 * Can be used to replace the base signal or superimpose CSV samples
 * alongside {@link SignalType}, {@link WaveOption}, and {@link NoiseOption}.
 */
public enum CsvOption {
    NONE("None (Disabled)"),
    REPLACE("Replace Signal with CSV"),
    ADDITIVE("Superimpose CSV (+)");

    private final String displayName;

    CsvOption(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static CsvOption fromDisplayName(String text) {
        if (text == null) return NONE;
        for (CsvOption opt : values()) {
            if (opt.displayName.equalsIgnoreCase(text.trim()) || opt.name().equalsIgnoreCase(text.trim())) {
                return opt;
            }
        }
        String lower = text.trim().toLowerCase();
        if (lower.contains("replace")) return REPLACE;
        if (lower.contains("add") || lower.contains("superimpose") || lower.contains("+")) return ADDITIVE;
        return NONE;
    }
}
