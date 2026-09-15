package ui.managers;

import javafx.application.Platform;
import ui.UI_Main;

/**
 * Stand-in for the product's {@code TerminalManager}.
 *
 * <p>
 * Only the one method the Signals band calls is implemented. The real class
 * does considerably more -- process streams, error routing, run state -- none
 * of which the band touches. Keeping the signature identical means
 * {@code SignalRibbon} compiles unchanged against either version, which is the
 * whole point of the shim.
 * </p>
 *
 * <p>
 * Harness file: deleted at integration.
 * </p>
 */
public final class TerminalManager {

    private TerminalManager() {
    }

    /**
     * Writes one line to the command window.
     *
     * @param ide     the harness window; null falls back to standard output
     * @param message the line to write
     */
    public static void println(UI_Main ide, String message) {
        if (ide == null) {
            System.out.println(message);
            return;
        }
        if (Platform.isFxApplicationThread()) {
            ide.println(message);
        } else {
            Platform.runLater(() -> ide.println(message));
        }
    }
}
