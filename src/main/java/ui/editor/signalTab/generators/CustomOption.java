package ui.editor.signalTab.generators;

/**
 * Top-level Custom Option available for mathematical formula synthesis.
 * Can be used to replace the base signal or superimpose a custom formula
 * alongside {@link SignalType}, {@link WaveOption}, and {@link NoiseOption}.
 */
public enum CustomOption {
    NONE("None (Disabled)"),
    REPLACE("Replace Base with Formula"),
    ADDITIVE("Superimpose Formula (+)");

    private final String displayName;

    CustomOption(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static CustomOption fromDisplayName(String text) {
        if (text == null) return NONE;
        for (CustomOption opt : values()) {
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
