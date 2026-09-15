package ui.editor.signalTab.real;

import java.util.Collections;
import java.util.List;

/**
 * Encapsulates the hardware presence and operational status of an input sensor source.
 */
public record SourceAvailability(Status status, String message, List<String> detectedDevices) {

    public enum Status {
        AVAILABLE("Available", "✓", "#2ecc71"),
        UNAVAILABLE("Unavailable", "⚠", "#e67e22"),
        NOT_DETECTED("Not Detected", "✗", "#e74c3c"),
        NOT_SUPPORTED("Not Supported", "⊘", "#95a5a6"),
        PERMISSION_REQUIRED("Permission Required", "🔒", "#f39c12");

        private final String label;
        private final String badge;
        private final String colorHex;

        Status(String label, String badge, String colorHex) {
            this.label = label;
            this.badge = badge;
            this.colorHex = colorHex;
        }

        public String getLabel() {
            return label;
        }

        public String getBadge() {
            return badge;
        }

        public String getColorHex() {
            return colorHex;
        }
    }

    public static SourceAvailability available(String message, List<String> devices) {
        return new SourceAvailability(Status.AVAILABLE, message, devices != null ? List.copyOf(devices) : List.of());
    }

    public static SourceAvailability notDetected(String message) {
        return new SourceAvailability(Status.NOT_DETECTED, message, List.of());
    }

    public static SourceAvailability notSupported(String message) {
        return new SourceAvailability(Status.NOT_SUPPORTED, message, List.of());
    }

    public static SourceAvailability unavailable(String message) {
        return new SourceAvailability(Status.UNAVAILABLE, message, List.of());
    }

    public static SourceAvailability permissionRequired(String message) {
        return new SourceAvailability(Status.PERMISSION_REQUIRED, message, List.of());
    }

    public boolean isOperational() {
        return status == Status.AVAILABLE;
    }
}
