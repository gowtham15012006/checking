package ui.editor.signalTab;

import java.io.File;
import java.io.InputStream;
import java.util.List;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import ui.UI_Main;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.outputs.Hdf5DataLogger;

/**
 * HDF5 Continuous Logger & Export Center, accessible from the Signals ribbon.
 *
 * <p>
 * Manages high-performance continuous HDF5 data streaming and batch exports for
 * all sensor inputs (Real/Artificial) and actuator outputs (Real/Artificial).
 * </p>
 */
public final class UI_Signal_Extract_Main {

    private static final String NAVY_BLUE = "#004073";
    private static final String FOOTER_GREY = "#d9dcdf";
    private static final String FOOTER_RULE = "#c2c7cc";
    private static final String ICON_PATH = "/icons/ic_18_nc.PNG";
    private static final String WINDOW_TITLE = "HDF5 Data Logging & Export Center";

    private static Stage window;

    private UI_Signal_Extract_Main() {
    }

    /**
     * Opens the HDF5 Data Logging and Export window.
     *
     * @param ide the IDE controller
     */
    public static void open(UI_Main ide) {
        if (window != null && window.isShowing()) {
            window.toFront();
            window.requestFocus();
            return;
        }

        window = new Stage();
        window.setTitle(WINDOW_TITLE);
        window.setResizable(false);
        window.initModality(Modality.NONE);

        applyWindowIcon(window);

        if (ide != null && ide.stage != null) {
            window.initOwner(ide.stage);
        }

        Label title = new Label(WINDOW_TITLE);
        title.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");

        HBox titleBar = new HBox(title);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(10, 16, 10, 16));
        titleBar.setStyle("-fx-background-color: " + NAVY_BLUE + ";");

        // Main content
        VBox content = new VBox(14);
        content.setPadding(new Insets(20, 24, 20, 24));
        content.setStyle("-fx-background-color: #f8fafc;");

        // Summary cards
        int sensorRealCount = SignalRegistry.list(Domain.SENSOR, Source.REAL).size();
        int sensorArtCount = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL).size();
        int actuatorRealCount = SignalRegistry.list(Domain.ACTUATOR, Source.REAL).size();
        int actuatorArtCount = SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL).size();
        int totalSignals = sensorRealCount + sensorArtCount + actuatorRealCount + actuatorArtCount;

        Label headerLbl = new Label("Sensors & Actuators Stream Repository");
        headerLbl.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1e293b;");

        Label statsLbl = new Label(String.format(
                "• Sensors: %d Real, %d Artificial\n• Actuators: %d Real, %d Artificial\n• Total Active Streams: %d",
                sensorRealCount, sensorArtCount, actuatorRealCount, actuatorArtCount, totalSignals));
        statsLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569; -fx-line-spacing: 4px;");

        Label statusLbl = new Label(Hdf5DataLogger.isLoggingActive()
                ? "● Continuous Logging ACTIVE: " + (Hdf5DataLogger.getCurrentTargetFile() != null ? Hdf5DataLogger.getCurrentTargetFile().getName() : "")
                : "○ Continuous Logging IDLE");
        statusLbl.setStyle(Hdf5DataLogger.isLoggingActive()
                ? "-fx-font-weight: bold; -fx-text-fill: #16a34a;"
                : "-fx-font-weight: bold; -fx-text-fill: #64748b;");

        // Action Buttons
        HBox buttonBox = new HBox(12);
        buttonBox.setAlignment(Pos.CENTER_LEFT);

        Button exportBtn = new Button("Export All to HDF5 (.h5)...");
        exportBtn.setStyle("-fx-background-color: #0284c7; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;");

        exportBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Export All Signals to HDF5");
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("HDF5 File (*.h5, *.hdf5)", "*.h5", "*.hdf5")
            );
            chooser.setInitialFileName("signals_export_" + System.currentTimeMillis() + ".h5");
            File f = chooser.showSaveDialog(window);
            if (f != null) {
                boolean ok = Hdf5DataLogger.exportAllRegistrySignals(f);
                if (ok) {
                    Alert a = new Alert(Alert.AlertType.INFORMATION, "All " + totalSignals + " signals successfully saved to:\n" + f.getAbsolutePath());
                    a.initOwner(window);
                    a.showAndWait();
                } else {
                    Alert a = new Alert(Alert.AlertType.ERROR, "Failed to save HDF5 file.");
                    a.initOwner(window);
                    a.showAndWait();
                }
            }
        });

        Button toggleLogBtn = new Button(Hdf5DataLogger.isLoggingActive() ? "Stop Continuous Logging" : "Start Continuous Logging...");
        toggleLogBtn.setStyle(Hdf5DataLogger.isLoggingActive()
                ? "-fx-background-color: #dc2626; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;"
                : "-fx-background-color: #16a34a; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;");

        toggleLogBtn.setOnAction(e -> {
            if (Hdf5DataLogger.isLoggingActive()) {
                Hdf5DataLogger.stopContinuousLogging();
                statusLbl.setText("○ Continuous Logging IDLE");
                statusLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #64748b;");
                toggleLogBtn.setText("Start Continuous Logging...");
                toggleLogBtn.setStyle("-fx-background-color: #16a34a; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;");
            } else {
                FileChooser chooser = new FileChooser();
                chooser.setTitle("Select Target HDF5 Log File");
                chooser.getExtensionFilters().addAll(
                        new FileChooser.ExtensionFilter("HDF5 Log (*.h5, *.hdf5)", "*.h5", "*.hdf5")
                );
                chooser.setInitialFileName("live_telemetry_" + System.currentTimeMillis() + ".h5");
                File f = chooser.showSaveDialog(window);
                if (f != null) {
                    Hdf5DataLogger.startContinuousLogging(f);
                    statusLbl.setText("● Continuous Logging ACTIVE: " + f.getName());
                    statusLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #16a34a;");
                    toggleLogBtn.setText("Stop Continuous Logging");
                    toggleLogBtn.setStyle("-fx-background-color: #dc2626; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 4; -fx-cursor: hand;");
                }
            }
        });

        buttonBox.getChildren().addAll(exportBtn, toggleLogBtn);
        content.getChildren().addAll(headerLbl, statsLbl, statusLbl, buttonBox);

        HBox footerBar = new HBox();
        footerBar.setMinHeight(27);
        footerBar.setPrefHeight(27);
        footerBar.setStyle(
                "-fx-background-color: " + FOOTER_GREY + ";"
                        + "-fx-border-color: " + FOOTER_RULE + " transparent transparent transparent;"
                        + "-fx-border-width: 1 0 0 0;");

        BorderPane root = new BorderPane();
        root.setTop(titleBar);
        root.setCenter(content);
        root.setBottom(footerBar);

        Scene scene = new Scene(root, 520, 270);
        if (ide != null && ide.stage != null && ide.stage.getScene() != null) {
            scene.getStylesheets().addAll(ide.stage.getScene().getStylesheets());
        }

        window.setScene(scene);
        window.setOnHidden(event -> window = null);
        window.show();
        window.centerOnScreen();
    }

    private static void applyWindowIcon(Stage stage) {
        try (InputStream in = UI_Signal_Extract_Main.class.getResourceAsStream(ICON_PATH)) {
            if (in == null) return;
            Image icon = new Image(in);
            if (!icon.isError()) {
                stage.getIcons().add(icon);
            }
        } catch (Exception ignored) {
        }
    }
}
