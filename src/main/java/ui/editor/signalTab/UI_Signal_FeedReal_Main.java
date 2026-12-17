package ui.editor.signalTab;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.util.Duration;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import com.fazecast.jSerialComm.SerialPort;

import ui.UI_Main;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.SignalRegistryListener;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.generators.SignalCsvUtil;
import ui.editor.signalTab.nativebridge.AdcDacSliderPane;
import ui.editor.signalTab.real.A2dSignalSource;
import ui.editor.signalTab.real.CsvReplaySignalSource;
import ui.editor.signalTab.real.KeyboardSignalSource;
import ui.editor.signalTab.real.MicrophoneSignalSource;
import ui.editor.signalTab.real.MouseSignalSource;
import ui.editor.signalTab.real.RealSensorManager;
import ui.editor.signalTab.real.RealSignalSource;
import ui.editor.signalTab.real.RealSourceType;
import ui.editor.signalTab.real.SensorDetector;
import ui.editor.signalTab.real.SerialSignalSource;
import ui.editor.signalTab.real.SignalStatistics;
import ui.editor.signalTab.real.SourceAvailability;
import ui.editor.signalTab.real.TcpSignalSource;
import ui.editor.signalTab.real.TouchpadSignalSource;
import ui.editor.signalTab.real.UnsupportedHardwareSource;
import ui.editor.signalTab.real.WebcamSignalSource;
import ui.editor.signalTab.real.TemperatureSignalSource;

/**
 * Production Feed Real ingestion interface, opened from the Signals ribbon "Sensors" group.
 *
 * <p>Acquires physical and hardware signals from available laptop sensors (Microphone, Webcam,
 * Keyboard, Mouse), external hardware (Serial/COM, TCP/IP), and recorded data (CSV Replay).
 * Converts acquired traces into the project's standard {@link Signal} representation and publishes
 * into {@code SignalRegistry.Domain.SENSOR / Source.REAL}, making them immediately available for
 * Compare, Process, Fit, Transform, and Deliver.
 */
public final class UI_Signal_FeedReal_Main {

    private static final String NAVY_BLUE = "#004073";
    private static final String FOOTER_GREY = "#d9dcdf";
    private static final String FOOTER_RULE = "#c2c7cc";
    private static final String ICON_PATH = "/icons/ic_18_nc.PNG";
    private static final String WINDOW_TITLE = "Feed Real - Sensor & Input Acquisition";

    /** Maximum points rendered on the rolling real-time chart for high fluid 60 FPS performance. */
    private static final int MAX_CHART_POINTS = 1000;
    private static final int MAX_TABLE_PREVIEW = 1000;

    private static Stage window;
    private static UI_Main activeIde;
    private static int captureSequence = 1;

    // Core Manager
    private static final RealSensorManager sensorManager = new RealSensorManager();

    // Chart Animation Timer for 60 FPS rolling display
    private static AnimationTimer chartRefreshTimer;
    private static XYChart.Series<Number, Number> chartSeries;
    private static LineChart<Number, Number> liveChart;
    private static NumberAxis xAxis;
    private static NumberAxis yAxis;

    // UI Controls
    private static ComboBox<RealSourceType> sourceCombo;
    private static Label availabilityBadge;
    private static Label availabilityDesc;
    private static VBox dynamicConfigContainer;
    private static VBox capturePadContainer;

    // Controls Bar
    private static Button startBtn;
    private static Button pauseBtn;
    private static Button stopBtn;
    private static Button clearBtn;
    private static Button refreshDevicesBtn;
    private static Label deviceStatusBadge;

    // Stepping & Playback Scrubbing Controls
    private static Button stepBackBtn;
    private static Button stepFwdBtn;
    private static Button stepBackBtnLeft;
    private static Button stepFwdBtnLeft;
    private static ComboBox<String> stepSizeCombo;
    private static Slider playbackSlider;
    private static Label playbackStatusLabel;
    private static double currentPlaybackTime = 0.0;
    private static boolean isSteppingOrInspecting = false;

    // Indication Toast Notification Overlay (Left Bottom Side)
    private static StackPane notificationToast;
    private static VBox toastCard;
    private static Label toastTitle;
    private static SequentialTransition currentToastAnimation;

    // Registration Bar
    private static TextField nameField;
    private static TextField unitField;
    private static Button publishBtn;
    private static Button openCompareBtn;
    private static Label feedbackLabel;
    private static Label footerLabel;

    // Preview / Inspection Stack
    private static StackPane previewHost;
    private static TableView<SampleRow> sampleTableView;
    private static ToggleButton graphToggle;
    private static ToggleButton tableToggle;
    private static ImageView webcamThumbnail;
    private static ProgressBar vuMeter;

    // Statistics Card Labels
    private static Label statMin;
    private static Label statMax;
    private static Label statMean;
    private static Label statRms;
    private static Label statStdDev;
    private static Label statPeakToPeak;
    private static Label statSamples;
    private static Label statDuration;
    private static Label statRate;

    // Registered Real Signals Table
    private static TableView<Signal> registeredSignalsTable;
    private static final ObservableList<Signal> registeredSignalsList = FXCollections.observableArrayList();
    private static SignalRegistryListener registryListener;

    // Source Configuration Elements
    // Mic
    private static ComboBox<String> micDeviceCombo;
    private static ComboBox<Integer> micRateCombo;
    private static ComboBox<String> micChannelCombo;
    private static ComboBox<String> micDurationCombo;

    // Webcam
    private static ComboBox<Integer> webDeviceCombo;
    private static ComboBox<String> webResCombo;
    private static ComboBox<Integer> webFpsCombo;
    private static ComboBox<WebcamSignalSource.WebcamFeature> webFeatureCombo;

    // Keyboard
    private static ComboBox<KeyboardSignalSource.KeyboardSignalMode> keyModeCombo;
    private static ComboBox<String> keyFilterCombo;
    private static ComboBox<Integer> keyRateCombo;

    // Mouse
    private static ComboBox<MouseSignalSource.MouseSignalMode> mouseModeCombo;
    private static ComboBox<Integer> mouseRateCombo;

    // Serial
    private static ComboBox<String> serialPortCombo;
    private static ComboBox<Integer> serialBaudCombo;
    private static ComboBox<String> serialParityCombo;
    private static TextField serialUnitField;

    // TCP
    private static TextField tcpHostField;
    private static TextField tcpPortField;
    private static TextField tcpUnitField;

    // CSV
    private static File selectedCsvFile;
    private static Label csvPathLabel;
    private static ComboBox<String> csvSpeedCombo;
    private static Label csvInfoLabel;

    // Temperature Sensor (SimSensor ACPI Thermal Zone)
    private static TextField tempAmbientField;
    private static TextField tempForceField;
    private static TextField tempThrottleField;
    private static TextField tempFanField;
    private static TextField tempHotField;
    private static Slider tempHeatLoadSlider;
    private static Label tempHeatLoadLabel;
    private static ComboBox<Integer> tempRateCombo;
    private static ComboBox<TemperatureSignalSource.TemperatureUnit> tempUnitCombo;
    private static ComboBox<String> tempDurationCombo;
    private static VBox simSensorBox;
    private static Label tempAcpiTmpLabel;
    private static Label tempFanStatusLabel;
    private static Label tempThrottleStatusLabel;
    private static Label tempHotStatusLabel;
    private static Label tempTripNoteLabel;
    private static Button btnJumpThrottle;
    private static Button btnJumpFan;
    private static Button btnJumpHot;

    // A2D (Analog-to-Digital Converter) Source Controls
    private static AdcDacSliderPane a2dSliderPane;
    private static ComboBox<A2dSignalSource.InputDriveMode> a2dDriveModeCombo;
    private static ComboBox<String> a2dOutputModeCombo;
    private static ComboBox<Integer> a2dRateCombo;
    private static ComboBox<String> a2dDurationCombo;
    private static TextField a2dSineFreqField;
    private static Label a2dRingStatusLabel;

    public record SampleRow(int index, String time, String value) {
    }

    private UI_Signal_FeedReal_Main() {
    }

    /**
     * Opens the Feed Real window.
     */
    public static void open(UI_Main ide) {
        activeIde = ide;

        if (window != null && window.isShowing()) {
            window.toFront();
            window.requestFocus();
            return;
        }

        window = new Stage();
        window.setTitle(WINDOW_TITLE);
        window.setResizable(true);
        window.setMinWidth(1020);
        window.setMinHeight(680);
        window.initModality(Modality.NONE);

        applyWindowIcon(window);

        if (ide != null && ide.stage != null) {
            window.initOwner(ide.stage);
        }

        StackPane root = buildRoot();

        Scene scene = new Scene(root, 1100, 720);
        if (ide != null && ide.stage != null && ide.stage.getScene() != null) {
            scene.getStylesheets().addAll(ide.stage.getScene().getStylesheets());
        }

        window.setScene(scene);
        window.setOnHidden(event -> {
            stopCapture();
            stopChartRefreshTimer();
            if (registryListener != null) {
                SignalRegistry.removeRegistryListener(registryListener);
            }
            window = null;
        });

        // Register registry listener to refresh table when signals are added or removed
        registryListener = new SignalRegistryListener() {
            @Override
            public void onSignalAdded(Domain domain, Source source, Signal signal) {
                if (domain == Domain.SENSOR && source == Source.REAL) {
                    Platform.runLater(UI_Signal_FeedReal_Main::refreshRegisteredSignalsTable);
                }
            }

            @Override
            public void onSignalRemoved(Domain domain, Source source, Signal signal) {
                if (domain == Domain.SENSOR && source == Source.REAL) {
                    Platform.runLater(UI_Signal_FeedReal_Main::refreshRegisteredSignalsTable);
                }
            }
        };
        SignalRegistry.addRegistryListener(registryListener);

        refreshRegisteredSignalsTable();

        window.show();
        window.centerOnScreen();

        // Initialize default source
        onSourceSelected(RealSourceType.MICROPHONE);
    }

    // =========================================================================
    // Layout Construction
    // =========================================================================

    private static StackPane buildRoot() {
        BorderPane mainLayout = new BorderPane();

        // Header
        mainLayout.setTop(buildHeader());

        // Center SplitPane: Configuration (Left) & Preview + Data Table (Right)
        SplitPane split = new SplitPane();
        split.getItems().addAll(buildLeftPane(), buildRightPane());
        split.setDividerPositions(0.38);
        mainLayout.setCenter(split);

        // Footer
        mainLayout.setBottom(buildFooter());

        buildNotificationToast();

        StackPane root = new StackPane(mainLayout, notificationToast);
        StackPane.setAlignment(notificationToast, Pos.BOTTOM_LEFT);
        StackPane.setMargin(notificationToast, new Insets(0, 0, 36, 16));
        return root;
    }

    private static HBox buildHeader() {
        Label title = new Label(WINDOW_TITLE);
        title.setStyle("-fx-text-fill: white; -fx-font-size: 14.5px; -fx-font-weight: bold;");

        Label subtitle = new Label("Sensors Ribbon • Physical Sensor & Real Input Acquisition");
        subtitle.setStyle("-fx-text-fill: #bcd3e8; -fx-font-size: 11.5px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(12, title, spacer, subtitle);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 8, 16));
        bar.setStyle("-fx-background-color: " + NAVY_BLUE + ";");
        return bar;
    }

    private static ScrollPane buildLeftPane() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(12));
        panel.getStyleClass().add("signal-compare-controls");

        Label title = new Label("REAL INPUT SOURCE SELECTION");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        // 1. Source selector
        Label srcLabel = new Label("Select Real Input Source:");
        srcLabel.getStyleClass().add("signal-compare-controls-label");

        sourceCombo = new ComboBox<>();
        sourceCombo.getItems().addAll(RealSourceType.values());
        sourceCombo.setValue(RealSourceType.MICROPHONE);
        sourceCombo.setMaxWidth(Double.MAX_VALUE);
        sourceCombo.setOnAction(e -> onSourceSelected(sourceCombo.getValue()));

        // 2. Hardware Availability Card
        VBox availCard = buildAvailabilityCard();

        // 3. Dynamic Configuration Container
        dynamicConfigContainer = new VBox(8);
        dynamicConfigContainer.setPadding(new Insets(6, 0, 6, 0));

        // 4. Capture Pad Container (Keyboard / Mouse interactive area)
        capturePadContainer = new VBox(6);
        capturePadContainer.setVisible(false);
        capturePadContainer.setManaged(false);

        // 5. Recording Controls
        VBox recordControlsBox = buildRecordingControlsBox();

        // 6. Registration & Export Box
        VBox registrationBox = buildRegistrationBox();

        panel.getChildren().addAll(
                title,
                srcLabel,
                sourceCombo,
                availCard,
                new Separator(),
                dynamicConfigContainer,
                capturePadContainer,
                new Separator(),
                recordControlsBox,
                new Separator(),
                registrationBox
        );

        ScrollPane scroll = new ScrollPane(panel);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return scroll;
    }

    private static VBox buildAvailabilityCard() {
        availabilityBadge = new Label("✓ Available");
        availabilityBadge.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-radius: 3; -fx-background-color: #2ecc71; -fx-text-fill: white;");

        refreshDevicesBtn = new Button("↻ Refresh Devices");
        refreshDevicesBtn.setStyle("-fx-font-size: 10.5px; -fx-padding: 2 8 2 8;");
        refreshDevicesBtn.setOnAction(e -> onSourceSelected(sourceCombo.getValue()));

        HBox topRow = new HBox(8, availabilityBadge, refreshDevicesBtn);
        topRow.setAlignment(Pos.CENTER_LEFT);

        availabilityDesc = new Label();
        availabilityDesc.setStyle("-fx-font-size: 11px; -fx-text-fill: #9aa5b1;");
        availabilityDesc.setWrapText(true);

        VBox card = new VBox(6, topRow, availabilityDesc);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: rgba(0, 0, 0, 0.15); -fx-border-color: #333c45; -fx-border-radius: 4; -fx-background-radius: 4;");
        return card;
    }

    private static VBox buildRecordingControlsBox() {
        Label secLabel = new Label("ACQUISITION CONTROLS");
        secLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        deviceStatusBadge = new Label("○ Device Inactive (OFF)");
        deviceStatusBadge.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #95a5a6; -fx-background-color: rgba(255, 255, 255, 0.08); -fx-padding: 2 8 2 8; -fx-background-radius: 10; -fx-border-color: #555e68; -fx-border-radius: 10;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(8, secLabel, spacer, deviceStatusBadge);
        topRow.setAlignment(Pos.CENTER_LEFT);

        startBtn = new Button("● Start");
        startBtn.setStyle("-fx-background-color: #d93838; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11.5px; -fx-padding: 4 14 4 14; -fx-background-radius: 3;");
        startBtn.setTooltip(new Tooltip("Start acquiring real signal data"));
        startBtn.setOnAction(e -> startCapture());

        pauseBtn = new Button("Ⅱ Pause");
        pauseBtn.setDisable(true);
        pauseBtn.setStyle("-fx-font-size: 11px; -fx-padding: 4 10 4 10;");
        pauseBtn.setOnAction(e -> togglePause());

        stopBtn = new Button("■ Stop");
        stopBtn.setDisable(true);
        stopBtn.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 4 12 4 12; -fx-background-radius: 3;");
        stopBtn.setOnAction(e -> stopCapture());

        clearBtn = new Button("↻ Clear");
        clearBtn.setStyle("-fx-font-size: 11px; -fx-padding: 4 10 4 10;");
        clearBtn.setOnAction(e -> clearAcquisition());

        HBox btnRow = new HBox(8, startBtn, pauseBtn, stopBtn, clearBtn);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        stepBackBtnLeft = new Button("⏮ Step Back");
        stepBackBtnLeft.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-padding: 4 10 4 10; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepBackBtnLeft.setTooltip(new Tooltip("Step backward in time across the acquired waveform"));
        stepBackBtnLeft.setMinWidth(Region.USE_PREF_SIZE);
        stepBackBtnLeft.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stepBackBtnLeft, Priority.ALWAYS);
        stepBackBtnLeft.setOnAction(e -> stepBackward());

        stepFwdBtnLeft = new Button("Step Fwd ⏭");
        stepFwdBtnLeft.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-padding: 4 10 4 10; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepFwdBtnLeft.setTooltip(new Tooltip("Step forward in time across the acquired waveform"));
        stepFwdBtnLeft.setMinWidth(Region.USE_PREF_SIZE);
        stepFwdBtnLeft.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stepFwdBtnLeft, Priority.ALWAYS);
        stepFwdBtnLeft.setOnAction(e -> stepForward());

        HBox steppingRow = new HBox(8, stepBackBtnLeft, stepFwdBtnLeft);
        steppingRow.setAlignment(Pos.CENTER_LEFT);

        // Level meter (Microphone VU)
        HBox levelRow = new HBox(8);
        levelRow.setAlignment(Pos.CENTER_LEFT);
        Label vuLabel = new Label("Level:");
        vuLabel.getStyleClass().add("signal-compare-controls-label");
        vuMeter = new ProgressBar(0.0);
        vuMeter.setPrefWidth(120);
        vuMeter.setPrefHeight(14);
        vuMeter.setStyle("-fx-accent: #2ecc71;");
        levelRow.getChildren().addAll(vuLabel, vuMeter);

        return new VBox(6, secLabel, btnRow, steppingRow, levelRow);
    }

    private static VBox buildRegistrationBox() {
        Label title = new Label("SIGNAL REGISTRATION");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        Label nameLbl = new Label("Signal Name:");
        nameLbl.getStyleClass().add("signal-compare-controls-label");
        nameField = new TextField("Mic Acoustic " + captureSequence);
        nameField.setStyle("-fx-font-size: 11px;");

        Label unitLbl = new Label("Unit:");
        unitLbl.getStyleClass().add("signal-compare-controls-label");
        unitField = new TextField("mV");
        unitField.setStyle("-fx-font-size: 11px;");

        HBox metaRow = new HBox(8,
                new VBox(2, nameLbl, nameField),
                new VBox(2, unitLbl, unitField));
        HBox.setHgrow(metaRow.getChildren().get(0), Priority.ALWAYS);
        metaRow.getChildren().get(1).setStyle("-fx-pref-width: 75px;");

        publishBtn = new Button("Publish to Registry");
        publishBtn.setDisable(true);
        publishBtn.setMaxWidth(Double.MAX_VALUE);
        publishBtn.setStyle("-fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11.5px; -fx-padding: 5 14 5 14; -fx-background-radius: 3;");
        publishBtn.setTooltip(new Tooltip("Register signal into SignalRegistry (Domain: SENSOR, Source: REAL)"));
        publishBtn.setOnAction(e -> publishSignalToRegistry());

        openCompareBtn = new Button("Open Compare ➔");
        openCompareBtn.setVisible(false);
        openCompareBtn.setStyle("-fx-background-color: transparent; -fx-border-color: #1f6fb2; -fx-border-radius: 3; -fx-text-fill: #5cb3f0; -fx-font-size: 11px; -fx-cursor: hand;");
        openCompareBtn.setOnAction(e -> openCompareWindow());

        HBox actionRow = new HBox(8, openCompareBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        feedbackLabel = new Label();
        feedbackLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
        feedbackLabel.setWrapText(true);

        return new VBox(6, title, metaRow, publishBtn, actionRow, feedbackLabel);
    }

    private static VBox buildRightPane() {
        VBox pane = new VBox(8);
        pane.setPadding(new Insets(12));

        // 1. Toolbar: View toggles (Graph / Table) + Buffer label
        graphToggle = new ToggleButton("📈 Live Waveform Graph");
        graphToggle.setSelected(true);
        graphToggle.getStyleClass().add("signal-compare-toggle");

        tableToggle = new ToggleButton("📋 Sample Data Table");
        tableToggle.getStyleClass().add("signal-compare-toggle");

        ToggleGroup viewGroup = new ToggleGroup();
        graphToggle.setToggleGroup(viewGroup);
        tableToggle.setToggleGroup(viewGroup);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label viewLabel = new Label("Display View:");
        viewLabel.getStyleClass().add("signal-compare-controls-label");

        HBox toolbar = new HBox(8, viewLabel, graphToggle, tableToggle, spacer);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(2, 4, 2, 4));

        // 2. Center Preview Host (Graph / Table Stack)
        previewHost = new StackPane();
        VBox.setVgrow(previewHost, Priority.ALWAYS);

        buildLiveChart();
        buildSampleTableView();

        updateViewInHost(liveChart);

        graphToggle.setOnAction(e -> updateViewInHost(liveChart));
        tableToggle.setOnAction(e -> {
            updateSampleTableView();
            updateViewInHost(sampleTableView);
        });

        // 3. Playback / Stepping Controls Bar
        HBox playbackBar = buildPlaybackBar();

        // 4. Signal Statistics Card
        VBox statsCard = buildStatisticsCard();

        // 5. Registered Real Signals Table
        VBox regTableBox = buildRegisteredSignalsBox();

        pane.getChildren().addAll(toolbar, previewHost, playbackBar, statsCard, regTableBox);
        return pane;
    }

    private static HBox buildPlaybackBar() {
        stepBackBtn = new Button("⏮ Step Back");
        stepBackBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepBackBtn.setTooltip(new Tooltip("Step backward in time across the acquired waveform"));
        stepBackBtn.setOnAction(e -> stepBackward());

        stepFwdBtn = new Button("Step Fwd ⏭");
        stepFwdBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepFwdBtn.setTooltip(new Tooltip("Step forward in time across the acquired waveform"));
        stepFwdBtn.setOnAction(e -> stepForward());

        Label stepLabel = new Label("Step:");
        stepLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #9aa5b1;");

        stepSizeCombo = new ComboBox<>();
        stepSizeCombo.getItems().addAll("0.1 s", "0.25 s", "0.5 s", "1.0 s", "2.0 s");
        stepSizeCombo.setValue("0.5 s");
        stepSizeCombo.setStyle("-fx-font-size: 11px;");
        stepSizeCombo.setPrefWidth(82);

        playbackSlider = new Slider(0.0, 10.0, 0.0);
        playbackSlider.setMaxWidth(Double.MAX_VALUE);
        playbackSlider.setPrefHeight(14);
        playbackSlider.setStyle("-fx-accent: #2ecc71;");
        HBox.setHgrow(playbackSlider, Priority.ALWAYS);

        playbackSlider.valueChangingProperty().addListener((obs, wasChanging, isChanging) -> {
            if (!isChanging) {
                seekToTime(playbackSlider.getValue());
            }
        });
        playbackSlider.setOnMouseClicked(e -> seekToTime(playbackSlider.getValue()));

        playbackStatusLabel = new Label("● Ready");
        playbackStatusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #2ecc71;");
        playbackStatusLabel.setMinWidth(Region.USE_PREF_SIZE);

        HBox bar = new HBox(6, stepBackBtn, stepFwdBtn, stepLabel, stepSizeCombo, playbackSlider, playbackStatusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(3, 0, 3, 0));
        return bar;
    }

    private static void updateViewInHost(javafx.scene.Node contentNode) {
        previewHost.getChildren().setAll(contentNode, webcamThumbnail);
        StackPane.setAlignment(webcamThumbnail, Pos.TOP_RIGHT);
        StackPane.setMargin(webcamThumbnail, new Insets(10, 20, 0, 0));
    }

    private static void buildLiveChart() {
        xAxis = new NumberAxis();
        xAxis.setLabel("Time (s)");
        xAxis.setForceZeroInRange(false);

        yAxis = new NumberAxis();
        yAxis.setLabel("Value (mV)");
        yAxis.setForceZeroInRange(false);

        liveChart = new LineChart<>(xAxis, yAxis);
        liveChart.setCreateSymbols(false);
        liveChart.setAnimated(false);
        liveChart.setLegendVisible(true);
        liveChart.getStyleClass().add("signal-compare-chart");

        chartSeries = new XYChart.Series<>();
        chartSeries.setName("Live Acquired Signal");
        liveChart.getData().add(chartSeries);

        // Float webcam preview in top-right corner of preview host
        webcamThumbnail = new ImageView();
        webcamThumbnail.setFitWidth(140);
        webcamThumbnail.setFitHeight(105);
        webcamThumbnail.setPreserveRatio(true);
        webcamThumbnail.setVisible(false);
        webcamThumbnail.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.6), 6, 0, 0, 2);");
    }

    private static void buildSampleTableView() {
        sampleTableView = new TableView<>();
        sampleTableView.setPlaceholder(new Label("No samples recorded yet. Click 'Start' to begin acquisition."));

        TableColumn<SampleRow, Integer> idxCol = new TableColumn<>("#");
        idxCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().index()));
        idxCol.setPrefWidth(65);

        TableColumn<SampleRow, String> timeCol = new TableColumn<>("Time (s)");
        timeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().time()));
        timeCol.setPrefWidth(120);

        TableColumn<SampleRow, String> valCol = new TableColumn<>("Value");
        valCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().value()));
        valCol.setPrefWidth(140);

        sampleTableView.getColumns().setAll(idxCol, timeCol, valCol);
        sampleTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    private static VBox buildStatisticsCard() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(6);
        grid.setPadding(new Insets(8));

        statMin = createMetricVal("0.000");
        statMax = createMetricVal("0.000");
        statMean = createMetricVal("0.000");
        statRms = createMetricVal("0.000");
        statStdDev = createMetricVal("0.000");
        statPeakToPeak = createMetricVal("0.000");
        statSamples = createMetricVal("0");
        statDuration = createMetricVal("0.000 s");
        statRate = createMetricVal("0 Hz");

        grid.add(createMetricBox("Minimum", statMin), 0, 0);
        grid.add(createMetricBox("Maximum", statMax), 1, 0);
        grid.add(createMetricBox("Mean", statMean), 2, 0);
        grid.add(createMetricBox("RMS", statRms), 3, 0);
        grid.add(createMetricBox("Std Dev", statStdDev), 4, 0);

        grid.add(createMetricBox("Peak-to-Peak", statPeakToPeak), 0, 1);
        grid.add(createMetricBox("Samples", statSamples), 1, 1);
        grid.add(createMetricBox("Duration", statDuration), 2, 1);
        grid.add(createMetricBox("Sampling Rate", statRate), 3, 1);

        VBox card = new VBox(4, grid);
        card.setStyle("-fx-background-color: rgba(35, 42, 49, 0.45); -fx-border-color: #333c45; -fx-border-radius: 4; -fx-background-radius: 4;");
        return card;
    }

    private static VBox createMetricBox(String label, Label valueLabel) {
        Label lbl = new Label(label);
        lbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #9aa5b1;");
        VBox box = new VBox(1, lbl, valueLabel);
        return box;
    }

    private static Label createMetricVal(String defaultText) {
        Label val = new Label(defaultText);
        val.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #e8ecf1;");
        return val;
    }

    private static VBox buildRegisteredSignalsBox() {
        Label title = new Label("REGISTERED REAL SIGNALS IN REGISTRY (Domain: SENSOR / Source: REAL)");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        registeredSignalsTable = new TableView<>(registeredSignalsList);
        registeredSignalsTable.setPrefHeight(130);
        registeredSignalsTable.setPlaceholder(new Label("No real signals registered in registry yet."));

        TableColumn<Signal, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().id()));
        idCol.setPrefWidth(75);

        TableColumn<Signal, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().name()));
        nameCol.setPrefWidth(160);

        TableColumn<Signal, String> devCol = new TableColumn<>("Device");
        devCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().deviceName()));
        devCol.setPrefWidth(140);

        TableColumn<Signal, String> rateCol = new TableColumn<>("Rate");
        rateCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%.0f Hz", c.getValue().sampleRate())));
        rateCol.setPrefWidth(75);

        TableColumn<Signal, String> samplesCol = new TableColumn<>("Samples");
        samplesCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%,d", c.getValue().length())));
        samplesCol.setPrefWidth(85);

        TableColumn<Signal, String> durCol = new TableColumn<>("Duration");
        durCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%.2f s", c.getValue().duration())));
        durCol.setPrefWidth(80);

        TableColumn<Signal, String> unitCol = new TableColumn<>("Unit");
        unitCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().unit()));
        unitCol.setPrefWidth(60);

        TableColumn<Signal, Void> actionCol = new TableColumn<>("Action");
        actionCol.setPrefWidth(130);
        actionCol.setCellFactory(col -> new javafx.scene.control.TableCell<>() {
            private final Button compBtn = new Button("Compare");
            private final Button delBtn = new Button("Remove");
            private final HBox box = new HBox(4, compBtn, delBtn);

            {
                compBtn.setStyle("-fx-font-size: 10px; -fx-padding: 1 6 1 6;");
                compBtn.setOnAction(e -> {
                    Signal realSig = getTableView().getItems().get(getIndex());
                    var artList = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
                    Signal art = artList.isEmpty() ? null : artList.get(0);
                    if (art != null && realSig != null) {
                        UI_Signal_SensorCompare_Main.open(activeIde, art, realSig);
                    }
                });

                delBtn.setStyle("-fx-font-size: 10px; -fx-padding: 1 6 1 6; -fx-text-fill: #e74c3c;");
                delBtn.setOnAction(e -> {
                    Signal realSig = getTableView().getItems().get(getIndex());
                    if (realSig != null) {
                        SignalRegistry.remove(Domain.SENSOR, Source.REAL, realSig);
                        feedbackLabel.setStyle("-fx-text-fill: #e67e22; -fx-font-size: 11px;");
                        feedbackLabel.setText("✓ Signal '" + realSig.name() + "' (" + realSig.id() + ") removed from Registry and deleted from HDF5 file.");
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        registeredSignalsTable.getColumns().setAll(idCol, nameCol, devCol, rateCol, samplesCol, durCol, unitCol, actionCol);
        registeredSignalsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        registeredSignalsTable.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                Signal sel = registeredSignalsTable.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    SignalRegistry.remove(Domain.SENSOR, Source.REAL, sel);
                    feedbackLabel.setStyle("-fx-text-fill: #e67e22; -fx-font-size: 11px;");
                    feedbackLabel.setText("✓ Signal '" + sel.name() + "' (" + sel.id() + ") removed from Registry and deleted from HDF5 file.");
                    event.consume();
                }
            }
        });

        ContextMenu contextMenu = new ContextMenu();
        MenuItem compareItem = new MenuItem("Compare Signal");
        compareItem.setOnAction(e -> {
            Signal sel = registeredSignalsTable.getSelectionModel().getSelectedItem();
            var artList = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
            Signal art = artList.isEmpty() ? null : artList.get(0);
            if (art != null && sel != null) {
                UI_Signal_SensorCompare_Main.open(activeIde, art, sel);
            }
        });
        MenuItem delItem = new MenuItem("Delete Signal");
        delItem.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold;");
        delItem.setOnAction(e -> {
            Signal sel = registeredSignalsTable.getSelectionModel().getSelectedItem();
            if (sel != null) {
                SignalRegistry.remove(Domain.SENSOR, Source.REAL, sel);
                feedbackLabel.setStyle("-fx-text-fill: #e67e22; -fx-font-size: 11px;");
                feedbackLabel.setText("✓ Signal '" + sel.name() + "' (" + sel.id() + ") removed from Registry and deleted from HDF5 file.");
            }
        });
        contextMenu.getItems().addAll(compareItem, new SeparatorMenuItem(), delItem);
        registeredSignalsTable.setContextMenu(contextMenu);

        return new VBox(4, title, registeredSignalsTable);
    }

    private static HBox buildFooter() {
        footerLabel = new Label("Source: Microphone | Status: Ready | Buffer: 0 samples");
        footerLabel.setStyle("-fx-text-fill: #33383d; -fx-font-size: 11.5px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox footer = new HBox(10, footerLabel, spacer);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(2, 14, 2, 14));
        footer.setMinHeight(28);
        footer.setPrefHeight(28);
        footer.setStyle(
                "-fx-background-color: " + FOOTER_GREY + ";"
                        + "-fx-border-color: " + FOOTER_RULE + " transparent transparent transparent;"
                        + "-fx-border-width: 1 0 0 0;");
        return footer;
    }

    // =========================================================================
    // Dynamic Source Configuration Builders
    // =========================================================================

    private static void onSourceSelected(RealSourceType type) {
        if (type == null) return;

        SourceAvailability avail = SensorDetector.detect(type);

        // Update badge and description
        availabilityBadge.setText(avail.status().getBadge() + " " + avail.status().getLabel());
        availabilityBadge.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-radius: 3; -fx-background-color: "
                + avail.status().getColorHex() + "; -fx-text-fill: white;");
        availabilityDesc.setText(avail.message());

        // Update dynamic config container
        dynamicConfigContainer.getChildren().clear();
        capturePadContainer.getChildren().clear();
        capturePadContainer.setVisible(false);
        capturePadContainer.setManaged(false);
        webcamThumbnail.setVisible(false);

        // Update defaults
        nameField.setText(getPrefixForType(type) + " " + captureSequence);
        unitField.setText(type.getDefaultUnit());
        yAxis.setLabel("Value (" + type.getDefaultUnit() + ")");

        switch (type) {
            case MICROPHONE -> buildMicrophoneConfig(avail);
            case WEBCAM -> buildWebcamConfig(avail);
            case KEYBOARD -> buildKeyboardConfig(avail);
            case MOUSE -> buildMouseConfig(avail);
            case TOUCHPAD -> buildTouchpadConfig(avail);
            case SERIAL -> buildSerialConfig(avail);
            case TCP_IP -> buildTcpConfig(avail);
            case TEMPERATURE_SENSOR -> buildTemperatureConfig(avail);
            case A2D_CONVERTER -> buildA2dConfig(avail);
            case CSV_REPLAY -> buildCsvReplayConfig(avail);
            default -> buildUnsupportedConfig(type, avail);
        }

        // Enable or disable start button based on availability
        if (type == RealSourceType.WEBCAM) {
            startBtn.setDisable(false);
            if (!avail.isOperational()) {
                availabilityBadge.setText("⚠️ Device Ready");
                availabilityBadge.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-radius: 3; -fx-background-color: #f39c12; -fx-text-fill: white;");
                availabilityDesc.setText("Initial probe timed out, but camera is ready. Select Camera Device (0 for built-in, 1 for USB) and click 'Start'.");
            }
        } else {
            startBtn.setDisable(!avail.isOperational());
        }

        // Update Device Status Badge
        updateDeviceStatus(type, null, false);
    }

    private static void buildMicrophoneConfig(SourceAvailability avail) {
        Label devLbl = new Label("Recording Device:");
        devLbl.getStyleClass().add("signal-compare-controls-label");

        micDeviceCombo = new ComboBox<>();
        if (!avail.detectedDevices().isEmpty()) {
            micDeviceCombo.getItems().addAll(avail.detectedDevices());
            micDeviceCombo.setValue(avail.detectedDevices().get(0));
        } else {
            micDeviceCombo.getItems().add("Default Microphone");
            micDeviceCombo.setValue("Default Microphone");
        }
        micDeviceCombo.setMaxWidth(Double.MAX_VALUE);

        Label rateLbl = new Label("Sample Rate:");
        rateLbl.getStyleClass().add("signal-compare-controls-label");
        micRateCombo = new ComboBox<>();
        micRateCombo.getItems().addAll(8000, 16000, 44100, 48000);
        micRateCombo.setValue(16000);

        Label chLbl = new Label("Channels:");
        chLbl.getStyleClass().add("signal-compare-controls-label");
        micChannelCombo = new ComboBox<>();
        micChannelCombo.getItems().addAll("Mono (1 ch)", "Stereo (2 ch)");
        micChannelCombo.setValue("Mono (1 ch)");

        HBox rateChanRow = new HBox(8,
                new VBox(2, rateLbl, micRateCombo),
                new VBox(2, chLbl, micChannelCombo));

        Label durLbl = new Label("Duration:");
        durLbl.getStyleClass().add("signal-compare-controls-label");
        micDurationCombo = new ComboBox<>();
        micDurationCombo.getItems().addAll("Continuous (Manual Stop)", "1.0 s", "2.0 s", "5.0 s", "10.0 s", "30.0 s");
        micDurationCombo.setValue("Continuous (Manual Stop)");
        micDurationCombo.setMaxWidth(Double.MAX_VALUE);

        dynamicConfigContainer.getChildren().addAll(
                devLbl, micDeviceCombo,
                rateChanRow,
                durLbl, micDurationCombo
        );
    }

    private static void buildWebcamConfig(SourceAvailability avail) {
        Label devLbl = new Label("Camera Device:");
        devLbl.getStyleClass().add("signal-compare-controls-label");
        webDeviceCombo = new ComboBox<>();
        webDeviceCombo.getItems().addAll(0, 1, 2);
        webDeviceCombo.setValue(0);

        Label resLbl = new Label("Resolution:");
        resLbl.getStyleClass().add("signal-compare-controls-label");
        webResCombo = new ComboBox<>();
        webResCombo.getItems().addAll("320x240", "640x480", "1280x720");
        webResCombo.setValue("640x480");

        HBox row1 = new HBox(8,
                new VBox(2, devLbl, webDeviceCombo),
                new VBox(2, resLbl, webResCombo));

        Label featLbl = new Label("Telemetry Feature Signal:");
        featLbl.getStyleClass().add("signal-compare-controls-label");
        webFeatureCombo = new ComboBox<>();
        webFeatureCombo.getItems().addAll(WebcamSignalSource.WebcamFeature.values());
        webFeatureCombo.setValue(WebcamSignalSource.WebcamFeature.AVERAGE_BRIGHTNESS);
        webFeatureCombo.setMaxWidth(Double.MAX_VALUE);
        webFeatureCombo.setOnAction(e -> {
            if (webFeatureCombo.getValue() != null) {
                unitField.setText(webFeatureCombo.getValue().getUnit());
                yAxis.setLabel("Value (" + webFeatureCombo.getValue().getUnit() + ")");
            }
        });

        Label fpsLbl = new Label("Target FPS:");
        fpsLbl.getStyleClass().add("signal-compare-controls-label");
        webFpsCombo = new ComboBox<>();
        webFpsCombo.getItems().addAll(15, 30, 60);
        webFpsCombo.setValue(30);

        dynamicConfigContainer.getChildren().addAll(
                row1,
                featLbl, webFeatureCombo,
                fpsLbl, webFpsCombo
        );
    }

    private static void buildKeyboardConfig(SourceAvailability avail) {
        Label modeLbl = new Label("Signal Mode:");
        modeLbl.getStyleClass().add("signal-compare-controls-label");
        keyModeCombo = new ComboBox<>();
        keyModeCombo.getItems().addAll(KeyboardSignalSource.KeyboardSignalMode.values());
        keyModeCombo.setValue(KeyboardSignalSource.KeyboardSignalMode.KEY_STATE);
        keyModeCombo.setMaxWidth(Double.MAX_VALUE);
        keyModeCombo.setOnAction(e -> {
            if (keyModeCombo.getValue() != null) {
                unitField.setText(keyModeCombo.getValue().getUnit());
                yAxis.setLabel("Value (" + keyModeCombo.getValue().getUnit() + ")");
            }
        });

        Label filterLbl = new Label("Key Filter:");
        filterLbl.getStyleClass().add("signal-compare-controls-label");
        keyFilterCombo = new ComboBox<>();
        keyFilterCombo.getItems().addAll("ALL", "SPACE", "ENTER", "ESCAPE", "UP", "DOWN", "A", "W", "S", "D");
        keyFilterCombo.setValue("ALL");

        Label rateLbl = new Label("Sampling Rate:");
        rateLbl.getStyleClass().add("signal-compare-controls-label");
        keyRateCombo = new ComboBox<>();
        keyRateCombo.getItems().addAll(20, 50, 100);
        keyRateCombo.setValue(50);

        dynamicConfigContainer.getChildren().addAll(
                modeLbl, keyModeCombo,
                filterLbl, keyFilterCombo,
                rateLbl, keyRateCombo
        );

        // Show interactive capture pad
        capturePadContainer.getChildren().clear();
        Label padTitle = new Label("KEYBOARD CAPTURE FOCUS PAD (Click here and tap keys)");
        padTitle.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        TextField focusPad = new TextField();
        focusPad.setPromptText("Click to focus, then press keys to generate signal...");
        focusPad.setEditable(false);
        focusPad.setStyle("-fx-alignment: center; -fx-font-size: 11px; -fx-background-color: rgba(31, 111, 178, 0.25); -fx-border-color: #1f6fb2; -fx-border-radius: 4;");

        focusPad.setOnKeyPressed(ke -> {
            if (sensorManager.getActiveSource() instanceof KeyboardSignalSource src) {
                src.onKeyEvent(ke, true);
                focusPad.setText("Key Pressed: " + ke.getCode().getName());
            }
        });

        focusPad.setOnKeyReleased(ke -> {
            if (sensorManager.getActiveSource() instanceof KeyboardSignalSource src) {
                src.onKeyEvent(ke, false);
                focusPad.setText("Key Released: " + ke.getCode().getName());
            }
        });

        capturePadContainer.getChildren().addAll(padTitle, focusPad);
        capturePadContainer.setVisible(true);
        capturePadContainer.setManaged(true);
    }

    private static void buildMouseConfig(SourceAvailability avail) {
        Label modeLbl = new Label("Signal Metric:");
        modeLbl.getStyleClass().add("signal-compare-controls-label");
        mouseModeCombo = new ComboBox<>();
        mouseModeCombo.getItems().addAll(MouseSignalSource.MouseSignalMode.values());
        mouseModeCombo.setValue(MouseSignalSource.MouseSignalMode.MOUSE_SPEED);
        mouseModeCombo.setMaxWidth(Double.MAX_VALUE);
        mouseModeCombo.setOnAction(e -> {
            if (mouseModeCombo.getValue() != null) {
                unitField.setText(mouseModeCombo.getValue().getUnit());
                yAxis.setLabel("Value (" + mouseModeCombo.getValue().getUnit() + ")");
            }
        });

        Label rateLbl = new Label("Sampling Rate:");
        rateLbl.getStyleClass().add("signal-compare-controls-label");
        mouseRateCombo = new ComboBox<>();
        mouseRateCombo.getItems().addAll(20, 50, 100);
        mouseRateCombo.setValue(50);

        dynamicConfigContainer.getChildren().addAll(
                modeLbl, mouseModeCombo,
                rateLbl, mouseRateCombo
        );

        // Show interactive capture pad
        capturePadContainer.getChildren().clear();
        Label padTitle = new Label("MOUSE MOTION CAPTURE PAD (Move cursor / click inside)");
        padTitle.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        StackPane mousePad = new StackPane(new Label("Move cursor or click inside this box"));
        mousePad.setPrefHeight(90);
        mousePad.setStyle("-fx-background-color: rgba(31, 111, 178, 0.2); -fx-border-color: #1f6fb2; -fx-border-radius: 4; -fx-cursor: crosshair;");

        mousePad.setOnMouseMoved(me -> {
            if (sensorManager.getActiveSource() instanceof MouseSignalSource src) {
                src.onMouseMove(me.getX(), me.getY());
            }
        });

        mousePad.setOnMousePressed(me -> {
            if (sensorManager.getActiveSource() instanceof MouseSignalSource src) {
                src.onMouseClick(true);
            }
        });

        mousePad.setOnMouseReleased(me -> {
            if (sensorManager.getActiveSource() instanceof MouseSignalSource src) {
                src.onMouseClick(false);
            }
        });

        capturePadContainer.getChildren().addAll(padTitle, mousePad);
        capturePadContainer.setVisible(true);
        capturePadContainer.setManaged(true);
    }

    private static void buildTouchpadConfig(SourceAvailability avail) {
        Label desc = new Label(TouchpadSignalSource.LIMITATION_MESSAGE);
        desc.setStyle("-fx-text-fill: #9aa5b1; -fx-font-size: 11.5px;");
        desc.setWrapText(true);
        dynamicConfigContainer.getChildren().add(desc);
    }

    private static void buildSerialConfig(SourceAvailability avail) {
        Label portLbl = new Label("COM Port:");
        portLbl.getStyleClass().add("signal-compare-controls-label");
        serialPortCombo = new ComboBox<>();
        if (!avail.detectedDevices().isEmpty()) {
            serialPortCombo.getItems().addAll(avail.detectedDevices());
            serialPortCombo.setValue(avail.detectedDevices().get(0));
        } else {
            serialPortCombo.getItems().add("No COM Ports");
            serialPortCombo.setValue("No COM Ports");
        }
        serialPortCombo.setMaxWidth(Double.MAX_VALUE);

        Label baudLbl = new Label("Baud Rate:");
        baudLbl.getStyleClass().add("signal-compare-controls-label");
        serialBaudCombo = new ComboBox<>();
        serialBaudCombo.getItems().addAll(9600, 19200, 38400, 57600, 115200, 230400);
        serialBaudCombo.setValue(9600);

        Label parLbl = new Label("Parity:");
        parLbl.getStyleClass().add("signal-compare-controls-label");
        serialParityCombo = new ComboBox<>();
        serialParityCombo.getItems().addAll("None (8N1)", "Even", "Odd");
        serialParityCombo.setValue("None (8N1)");

        HBox row = new HBox(8,
                new VBox(2, baudLbl, serialBaudCombo),
                new VBox(2, parLbl, serialParityCombo));

        dynamicConfigContainer.getChildren().addAll(
                portLbl, serialPortCombo,
                row
        );
    }

    private static void buildTcpConfig(SourceAvailability avail) {
        Label hostLbl = new Label("Host / IP Address:");
        hostLbl.getStyleClass().add("signal-compare-controls-label");
        tcpHostField = new TextField("127.0.0.1");

        Label portLbl = new Label("Port:");
        portLbl.getStyleClass().add("signal-compare-controls-label");
        tcpPortField = new TextField("5000");

        HBox row = new HBox(8,
                new VBox(2, hostLbl, tcpHostField),
                new VBox(2, portLbl, tcpPortField));

        Label tip = new Label("Client mode: Connects to a streaming numerical sensor server.");
        tip.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");

        dynamicConfigContainer.getChildren().addAll(row, tip);
    }

    private static void buildCsvReplayConfig(SourceAvailability avail) {
        Button browseBtn = new Button("Select CSV File...");
        browseBtn.setStyle("-fx-font-size: 11px;");
        browseBtn.setOnAction(e -> chooseCsvFile());

        csvPathLabel = new Label("No CSV file selected");
        csvPathLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #9aa5b1;");
        csvPathLabel.setWrapText(true);

        Label speedLbl = new Label("Replay Speed:");
        speedLbl.getStyleClass().add("signal-compare-controls-label");
        csvSpeedCombo = new ComboBox<>();
        csvSpeedCombo.getItems().addAll("0.25x", "0.5x", "1.0x (Real-time)", "2.0x", "5.0x", "Instant");
        csvSpeedCombo.setValue("1.0x (Real-time)");

        csvInfoLabel = new Label();
        csvInfoLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #2ecc71;");

        dynamicConfigContainer.getChildren().addAll(
                browseBtn, csvPathLabel,
                speedLbl, csvSpeedCombo,
                csvInfoLabel
        );
    }

    private static void buildTemperatureConfig(SourceAvailability avail) {
        // --- SimSensor (ACPI Thermal Zone) Container ---
        simSensorBox = new VBox(6);

        Label ambLbl = new Label("Ambient Baseline Temp (°C):");
        ambLbl.getStyleClass().add("signal-compare-controls-label");
        tempAmbientField = new TextField("25.0");
        tempAmbientField.textProperty().addListener((obs, oldV, newV) -> {
            try {
                double a = Double.parseDouble(newV.trim());
                if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                    tempSrc.setAmbientTempC(a);
                }
            } catch (Exception ignored) {
            }
        });

        Label heatLbl = new Label("Thermal Heat Load (Watts):");
        heatLbl.getStyleClass().add("signal-compare-controls-label");
        tempHeatLoadLabel = new Label("15.0 W (Normal Load)");
        tempHeatLoadLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #5cb3f0;");
        tempHeatLoadSlider = new Slider(0.0, 50.0, 15.0);
        tempHeatLoadSlider.setShowTickMarks(true);
        tempHeatLoadSlider.setShowTickLabels(true);
        tempHeatLoadSlider.setMajorTickUnit(10.0);
        tempHeatLoadSlider.setBlockIncrement(5.0);
        tempHeatLoadSlider.valueProperty().addListener((obs, oldV, newV) -> {
            double v = newV.doubleValue();
            String loadDesc = v < 8.0 ? "Idle" : (v < 25.0 ? "Normal Load" : (v < 38.0 ? "Heavy Load" : "Thermal Stress"));
            tempHeatLoadLabel.setText(String.format(Locale.ROOT, "%.1f W (%s)", v, loadDesc));
            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setHeatLoadWatts(v);
            }
        });

        // Quick thermal stress / idle preset buttons
        Label presetsLbl = new Label("Quick Heat Load Presets:");
        presetsLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #9aa5b1;");
        Button btnCool = new Button("❄️ Cool (0W)");
        Button btnIdle = new Button("🟢 Idle (5W)");
        Button btnNorm = new Button("🟡 Normal (15W)");
        Button btnStress = new Button("🔥 Stress (35W)");

        String presetBtnStyle = "-fx-font-size: 10px; -fx-padding: 3 6 3 6; -fx-background-color: #2b3947; -fx-text-fill: white; -fx-background-radius: 3; -fx-cursor: hand;";
        for (Button b : new Button[]{btnCool, btnIdle, btnNorm, btnStress}) {
            b.setStyle(presetBtnStyle);
        }
        btnCool.setOnAction(e -> tempHeatLoadSlider.setValue(0.0));
        btnIdle.setOnAction(e -> tempHeatLoadSlider.setValue(5.0));
        btnNorm.setOnAction(e -> tempHeatLoadSlider.setValue(15.0));
        btnStress.setOnAction(e -> tempHeatLoadSlider.setValue(35.0));

        HBox presetsRow = new HBox(5, btnCool, btnIdle, btnNorm, btnStress);
        presetsRow.setAlignment(Pos.CENTER_LEFT);

        // --- Custom / Default Trip Points Configuration ---
        Label threshHeader = new Label("Temperature Trip Thresholds (Custom / Default):");
        threshHeader.getStyleClass().add("signal-compare-controls-label");

        Label thrLbl = new Label("Throttle:");
        thrLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #9aa5b1;");
        tempThrottleField = new TextField("55.0");
        tempThrottleField.setPrefWidth(50);

        Label fanLbl = new Label("Fan:");
        fanLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #9aa5b1;");
        tempFanField = new TextField("70.0");
        tempFanField.setPrefWidth(50);

        Label hotLbl = new Label("Hot:");
        hotLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #9aa5b1;");
        tempHotField = new TextField("85.0");
        tempHotField.setPrefWidth(50);

        Button btnDefaultThresh = new Button("Defaults");
        btnDefaultThresh.setStyle("-fx-font-size: 10px; -fx-padding: 2 6 2 6; -fx-background-color: #34495e; -fx-text-fill: white; -fx-background-radius: 3; -fx-cursor: hand;");

        HBox threshInputsRow = new HBox(5, thrLbl, tempThrottleField, fanLbl, tempFanField, hotLbl, tempHotField, btnDefaultThresh);
        threshInputsRow.setAlignment(Pos.CENTER_LEFT);

        // Direct Temperature Jump / Force Controls
        Label forceLbl = new Label("Direct Temperature Force / Jump (°C):");
        forceLbl.getStyleClass().add("signal-compare-controls-label");

        tempForceField = new TextField("25.0");
        tempForceField.setPrefWidth(70);
        tempForceField.setPromptText("°C");

        Button btnSetTemp = new Button("Apply Temp");
        btnSetTemp.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8; -fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-background-radius: 3; -fx-cursor: hand;");
        btnSetTemp.setOnAction(e -> {
            try {
                double targetC = Double.parseDouble(tempForceField.getText().trim());
                if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                    tempSrc.setCurrentTempC(targetC);
                }
            } catch (Exception ignored) {
            }
            updateLiveTemperatureBadges();
        });

        Button btnJump25 = new Button("25°C");
        btnJumpThrottle = new Button("55°C (Throttle)");
        btnJumpFan = new Button("70°C (Fan)");
        btnJumpHot = new Button("85°C (Hot)");
        for (Button b : new Button[]{btnJump25, btnJumpThrottle, btnJumpFan, btnJumpHot}) {
            b.setStyle(presetBtnStyle);
        }

        Runnable syncThresholds = () -> {
            double thr = 55.0, fan = 70.0, hot = 85.0;
            try { thr = Double.parseDouble(tempThrottleField.getText().trim()); } catch (Exception ignored) {}
            try { fan = Double.parseDouble(tempFanField.getText().trim()); } catch (Exception ignored) {}
            try { hot = Double.parseDouble(tempHotField.getText().trim()); } catch (Exception ignored) {}

            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setPassiveTripC(thr);
                tempSrc.setActiveTripC(fan);
                tempSrc.setHotTripC(hot);
            }

            if (btnJumpThrottle != null) {
                btnJumpThrottle.setText(String.format(Locale.ROOT, "%.0f°C (Throttle)", thr));
            }
            if (btnJumpFan != null) {
                btnJumpFan.setText(String.format(Locale.ROOT, "%.0f°C (Fan)", fan));
            }
            if (btnJumpHot != null) {
                btnJumpHot.setText(String.format(Locale.ROOT, "%.0f°C (Hot)", hot));
            }
            if (tempTripNoteLabel != null) {
                tempTripNoteLabel.setText(String.format(Locale.ROOT, "Throttle: %.1f°C | Fan: %.1f°C | Hot: %.1f°C", thr, fan, hot));
            }
            updateLiveTemperatureBadges();
        };

        tempThrottleField.textProperty().addListener((o, ov, nv) -> syncThresholds.run());
        tempFanField.textProperty().addListener((o, ov, nv) -> syncThresholds.run());
        tempHotField.textProperty().addListener((o, ov, nv) -> syncThresholds.run());

        btnDefaultThresh.setOnAction(e -> {
            tempThrottleField.setText("55.0");
            tempFanField.setText("70.0");
            tempHotField.setText("85.0");
            syncThresholds.run();
        });

        btnJump25.setOnAction(e -> {
            tempForceField.setText("25.0");
            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setCurrentTempC(25.0);
            }
            updateLiveTemperatureBadges();
        });
        btnJumpThrottle.setOnAction(e -> {
            double v = 55.0;
            try { v = Double.parseDouble(tempThrottleField.getText().trim()); } catch (Exception ignored) {}
            tempForceField.setText(String.format(Locale.ROOT, "%.1f", v));
            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setCurrentTempC(v);
            }
            updateLiveTemperatureBadges();
        });
        btnJumpFan.setOnAction(e -> {
            double v = 70.0;
            try { v = Double.parseDouble(tempFanField.getText().trim()); } catch (Exception ignored) {}
            tempForceField.setText(String.format(Locale.ROOT, "%.1f", v));
            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setCurrentTempC(v);
            }
            updateLiveTemperatureBadges();
        });
        btnJumpHot.setOnAction(e -> {
            double v = 85.0;
            try { v = Double.parseDouble(tempHotField.getText().trim()); } catch (Exception ignored) {}
            tempForceField.setText(String.format(Locale.ROOT, "%.1f", v));
            if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
                tempSrc.setCurrentTempC(v);
            }
            updateLiveTemperatureBadges();
        });

        HBox forceRow = new HBox(5, tempForceField, btnSetTemp, btnJump25, btnJumpThrottle, btnJumpFan, btnJumpHot);
        forceRow.setAlignment(Pos.CENTER_LEFT);

        // ACPI Telemetry & Trip Points Card
        Label acpiHeader = new Label("ACPI THERMAL ZONE TELEMETRY");
        acpiHeader.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        tempAcpiTmpLabel = new Label("2982 dK (25.00 °C)");
        tempAcpiTmpLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #ecf0f1;");

        tempFanStatusLabel = new Label("FAN IDLE");
        tempFanStatusLabel.setStyle("-fx-background-color: #7f8c8d; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");

        tempThrottleStatusLabel = new Label("NOMINAL");
        tempThrottleStatusLabel.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");

        tempHotStatusLabel = new Label("NOMINAL");
        tempHotStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");

        HBox tmpRow = new HBox(6, new Label("ACPI _TMP:"), tempAcpiTmpLabel);
        tmpRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) tmpRow.getChildren().get(0)).setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");

        HBox fanRow = new HBox(6, new Label("Active Cooling (_AL0):"), tempFanStatusLabel);
        fanRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) fanRow.getChildren().get(0)).setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");

        HBox throttleRow = new HBox(6, new Label("Passive Trip (_PSV):"), tempThrottleStatusLabel);
        throttleRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) throttleRow.getChildren().get(0)).setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");

        HBox hotRow = new HBox(6, new Label("Thermal Status:"), tempHotStatusLabel);
        hotRow.setAlignment(Pos.CENTER_LEFT);
        ((Label) hotRow.getChildren().get(0)).setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");

        tempTripNoteLabel = new Label("Throttle: 55.0°C | Fan: 70.0°C | Hot: 85.0°C");
        tempTripNoteLabel.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #7f8c8d;");

        VBox acpiCard = new VBox(4, acpiHeader, tmpRow, fanRow, throttleRow, hotRow, tempTripNoteLabel);
        acpiCard.setStyle("-fx-background-color: rgba(255,255,255,0.04); -fx-border-color: #3e5062; -fx-border-radius: 4; -fx-padding: 8;");

        simSensorBox.getChildren().addAll(
                ambLbl, tempAmbientField,
                threshHeader, threshInputsRow,
                heatLbl, tempHeatLoadSlider, tempHeatLoadLabel,
                presetsLbl, presetsRow,
                forceLbl, forceRow,
                acpiCard
        );

        // --- Shared Rate, Unit & Duration Controls ---
        Label unitLbl = new Label("Display Unit:");
        unitLbl.getStyleClass().add("signal-compare-controls-label");
        tempUnitCombo = new ComboBox<>();
        tempUnitCombo.getItems().addAll(TemperatureSignalSource.TemperatureUnit.values());
        tempUnitCombo.setValue(TemperatureSignalSource.TemperatureUnit.CELSIUS);
        tempUnitCombo.setOnAction(e -> {
            if (tempUnitCombo.getValue() != null) {
                unitField.setText(tempUnitCombo.getValue().getSymbol());
                yAxis.setLabel("Temperature (" + tempUnitCombo.getValue().getSymbol() + ")");
            }
        });

        Label rateLbl = new Label("Sampling Rate:");
        rateLbl.getStyleClass().add("signal-compare-controls-label");
        tempRateCombo = new ComboBox<>();
        tempRateCombo.getItems().addAll(1, 5, 10, 20, 50);
        tempRateCombo.setValue(10);

        HBox rateUnitRow = new HBox(8,
                new VBox(2, rateLbl, tempRateCombo),
                new VBox(2, unitLbl, tempUnitCombo));

        Label durLbl = new Label("Duration:");
        durLbl.getStyleClass().add("signal-compare-controls-label");
        tempDurationCombo = new ComboBox<>();
        tempDurationCombo.getItems().addAll("Continuous (Manual Stop)", "5.0 s", "10.0 s", "30.0 s", "60.0 s");
        tempDurationCombo.setValue("Continuous (Manual Stop)");
        tempDurationCombo.setMaxWidth(Double.MAX_VALUE);

        dynamicConfigContainer.getChildren().addAll(
                simSensorBox,
                rateUnitRow,
                durLbl, tempDurationCombo
        );

        resetLiveTemperatureBadges();
    }

    private static void buildA2dConfig(SourceAvailability avail) {
        Label driveLbl = new Label("Analog Input Excitation Mode:");
        driveLbl.getStyleClass().add("signal-compare-controls-label");
        a2dDriveModeCombo = new ComboBox<>();
        a2dDriveModeCombo.getItems().addAll(A2dSignalSource.InputDriveMode.values());
        a2dDriveModeCombo.setValue(A2dSignalSource.InputDriveMode.MANUAL_SLIDER);
        a2dDriveModeCombo.setMaxWidth(Double.MAX_VALUE);

        Label freqLbl = new Label("Test Sine Frequency (Hz):");
        freqLbl.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1;");
        a2dSineFreqField = new TextField("1.0");
        a2dSineFreqField.setPrefWidth(70);
        HBox sineFreqRow = new HBox(8, freqLbl, a2dSineFreqField);
        sineFreqRow.setAlignment(Pos.CENTER_LEFT);
        sineFreqRow.setVisible(false);
        sineFreqRow.setManaged(false);

        a2dDriveModeCombo.valueProperty().addListener((o, ov, nv) -> {
            boolean isSine = (nv == A2dSignalSource.InputDriveMode.ANALOG_SINE_TEST);
            sineFreqRow.setVisible(isSine);
            sineFreqRow.setManaged(isSine);
            if (sensorManager.getActiveSource() instanceof A2dSignalSource a2dSrc && nv != null) {
                a2dSrc.setDriveMode(nv);
            }
        });

        a2dSineFreqField.textProperty().addListener((o, ov, nv) -> {
            try {
                double hz = Double.parseDouble(nv.trim());
                if (hz > 0 && sensorManager.getActiveSource() instanceof A2dSignalSource a2dSrc) {
                    a2dSrc.setSineFrequencyHz(hz);
                }
            } catch (Exception ignored) {
            }
        });

        Label outLbl = new Label("A2D Stream Output Mode:");
        outLbl.getStyleClass().add("signal-compare-controls-label");
        a2dOutputModeCombo = new ComboBox<>();
        a2dOutputModeCombo.getItems().addAll(
                "Quantized Voltage (float32 V)",
                "Digital Codes (uint32 counts)"
        );
        a2dOutputModeCombo.setValue("Quantized Voltage (float32 V)");
        a2dOutputModeCombo.setMaxWidth(Double.MAX_VALUE);
        a2dOutputModeCombo.setOnAction(e -> {
            boolean digital = a2dOutputModeCombo.getValue() != null && a2dOutputModeCombo.getValue().contains("uint32");
            unitField.setText(digital ? "counts" : "V");
            yAxis.setLabel(digital ? "Digital Code (uint32)" : "Quantized Voltage (V)");
            if (sensorManager.getActiveSource() instanceof A2dSignalSource a2dSrc) {
                a2dSrc.setOutputDigitalCodes(digital);
            }
        });

        a2dSliderPane = new AdcDacSliderPane("A2D CONVERTER (VOLTAGE ↔ DIGITAL)");
        a2dSliderPane.setOnValueChanged((bits, vMin, vMax, voltage, code) -> {
            if (sensorManager.getActiveSource() instanceof A2dSignalSource a2dSrc) {
                a2dSrc.setBitDepth(bits);
                a2dSrc.setVoltageRange(vMin, vMax);
                a2dSrc.setTargetVoltage(voltage);
            }
        });

        Label rateLbl = new Label("Sampling Rate (Hz):");
        rateLbl.getStyleClass().add("signal-compare-controls-label");
        a2dRateCombo = new ComboBox<>();
        a2dRateCombo.getItems().addAll(10, 20, 50, 100, 200, 500);
        a2dRateCombo.setValue(50);

        Label durLbl = new Label("Duration:");
        durLbl.getStyleClass().add("signal-compare-controls-label");
        a2dDurationCombo = new ComboBox<>();
        a2dDurationCombo.getItems().addAll("Continuous (Manual Stop)", "5.0 s", "10.0 s", "30.0 s", "60.0 s");
        a2dDurationCombo.setValue("Continuous (Manual Stop)");
        a2dDurationCombo.setMaxWidth(Double.MAX_VALUE);

        HBox rateDurRow = new HBox(8,
                new VBox(2, rateLbl, a2dRateCombo),
                new VBox(2, durLbl, a2dDurationCombo));
        HBox.setHgrow(rateDurRow.getChildren().get(1), Priority.ALWAYS);

        a2dRingStatusLabel = new Label("Ring Buffer (C++ float32 + uint32): Ready (0 / 16,384)");
        a2dRingStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #5cb3f0; -fx-padding: 4 6 4 6; -fx-background-color: rgba(255,255,255,0.04); -fx-border-color: #3e5062; -fx-border-radius: 3;");
        a2dRingStatusLabel.setMaxWidth(Double.MAX_VALUE);

        dynamicConfigContainer.getChildren().addAll(
                driveLbl, a2dDriveModeCombo,
                sineFreqRow,
                outLbl, a2dOutputModeCombo,
                a2dSliderPane,
                rateDurRow,
                a2dRingStatusLabel
        );
    }

    private static void updateLiveTemperatureBadges() {
        if (sensorManager.getActiveSource() instanceof TemperatureSignalSource tempSrc) {
            double currentC = tempSrc.getCurrentTempC();
            long deciK = Math.round((currentC + 273.15) * 10.0);

            if (tempAcpiTmpLabel != null) {
                tempAcpiTmpLabel.setText(String.format(Locale.ROOT, "%d dK (%.2f °C)", deciK, currentC));
            }

            if (tempFanStatusLabel != null) {
                if (tempSrc.isFanActive()) {
                    tempFanStatusLabel.setText("❄️ FAN ON");
                    tempFanStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                } else {
                    tempFanStatusLabel.setText("FAN IDLE");
                    tempFanStatusLabel.setStyle("-fx-background-color: #7f8c8d; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                }
            }

            if (tempThrottleStatusLabel != null) {
                if (tempSrc.isThrottled()) {
                    tempThrottleStatusLabel.setText("⚠️ THROTTLED");
                    tempThrottleStatusLabel.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                } else {
                    tempThrottleStatusLabel.setText("NOMINAL");
                    tempThrottleStatusLabel.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                }
            }

            if (tempHotStatusLabel != null) {
                if (tempSrc.isHotAlert()) {
                    tempHotStatusLabel.setText("🔥 CRITICAL HOT");
                    tempHotStatusLabel.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                } else {
                    tempHotStatusLabel.setText("NOMINAL");
                    tempHotStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                }
            }
        } else {
            // Before starting acquisition, display preview based on input field
            try {
                double targetC = Double.parseDouble(tempForceField != null && !tempForceField.getText().isBlank() ? tempForceField.getText().trim() : "25.0");
                double thr = Double.parseDouble(tempThrottleField != null && !tempThrottleField.getText().isBlank() ? tempThrottleField.getText().trim() : "55.0");
                double fan = Double.parseDouble(tempFanField != null && !tempFanField.getText().isBlank() ? tempFanField.getText().trim() : "70.0");
                double hot = Double.parseDouble(tempHotField != null && !tempHotField.getText().isBlank() ? tempHotField.getText().trim() : "85.0");

                long deciK = Math.round((targetC + 273.15) * 10.0);
                if (tempAcpiTmpLabel != null) {
                    tempAcpiTmpLabel.setText(String.format(Locale.ROOT, "%d dK (%.2f °C)", deciK, targetC));
                }
                if (tempFanStatusLabel != null) {
                    if (targetC >= fan) {
                        tempFanStatusLabel.setText("❄️ FAN ON");
                        tempFanStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    } else {
                        tempFanStatusLabel.setText("FAN IDLE");
                        tempFanStatusLabel.setStyle("-fx-background-color: #7f8c8d; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    }
                }
                if (tempThrottleStatusLabel != null) {
                    if (targetC >= thr) {
                        tempThrottleStatusLabel.setText("⚠️ THROTTLED");
                        tempThrottleStatusLabel.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    } else {
                        tempThrottleStatusLabel.setText("NOMINAL");
                        tempThrottleStatusLabel.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    }
                }
                if (tempHotStatusLabel != null) {
                    if (targetC >= hot) {
                        tempHotStatusLabel.setText("🔥 CRITICAL HOT");
                        tempHotStatusLabel.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    } else {
                        tempHotStatusLabel.setText("NOMINAL");
                        tempHotStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private static void resetLiveTemperatureBadges() {
        if (tempAcpiTmpLabel != null) {
            tempAcpiTmpLabel.setText("2982 dK (25.00 °C)");
        }
        if (tempFanStatusLabel != null) {
            tempFanStatusLabel.setText("FAN IDLE");
            tempFanStatusLabel.setStyle("-fx-background-color: #7f8c8d; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
        }
        if (tempThrottleStatusLabel != null) {
            tempThrottleStatusLabel.setText("NOMINAL");
            tempThrottleStatusLabel.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
        }
        if (tempHotStatusLabel != null) {
            tempHotStatusLabel.setText("NOMINAL");
            tempHotStatusLabel.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10px;");
        }
    }

    private static void buildUnsupportedConfig(RealSourceType type, SourceAvailability avail) {
        Label msg = new Label(type.getDisplayName() + " is not physically detected on this laptop hardware.\n"
                + "Signals_Base does not generate fake sensor readings.\n"
                + "Please connect an external sensor via Serial/COM or use CSV/File Replay to simulate this sensor.");
        msg.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #e74c3c;");
        msg.setWrapText(true);
        dynamicConfigContainer.getChildren().add(msg);
    }

    // =========================================================================
    // Acquisition Logic
    // =========================================================================

    private static void startCapture() {
        RealSourceType type = sourceCombo.getValue();
        if (type == null) return;

        try {
            RealSignalSource source = instantiateSource(type);
            sensorManager.setActiveSource(source);

            // Configure UI
            startBtn.setDisable(true);
            pauseBtn.setDisable(false);
            pauseBtn.setText("Ⅱ Pause");
            stopBtn.setDisable(false);
            sourceCombo.setDisable(true);
            publishBtn.setDisable(true);
            feedbackLabel.setText("");

            chartSeries.setName(source.getName());
            chartSeries.getData().clear();
            isSteppingOrInspecting = false;
            currentPlaybackTime = 0.0;
            if (playbackSlider != null) {
                playbackSlider.setValue(0.0);
                playbackSlider.setMax(10.0);
            }
            if (playbackStatusLabel != null) {
                playbackStatusLabel.setText("● Live");
            }
            startChartRefreshTimer();

            if (type == RealSourceType.WEBCAM) {
                webcamThumbnail.setVisible(true);
            }

            sensorManager.start(
                    // Live Level (VU meter)
                    level -> Platform.runLater(() -> {
                        vuMeter.setProgress(level);
                        updateLiveTemperatureBadges();
                    }),
                    // Frame image thumbnail (Webcam)
                    img -> Platform.runLater(() -> webcamThumbnail.setImage(img)),
                    // Status message
                    msg -> Platform.runLater(() -> footerLabel.setText(msg)),
                    // Error handler
                    err -> Platform.runLater(() -> {
                        stopCapture();
                        feedbackLabel.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 11px;");
                        feedbackLabel.setText("Capture error: " + err);
                    }),
                    // Completion handler (e.g. Duration completed, CSV finished, Stream ended)
                    () -> Platform.runLater(UI_Signal_FeedReal_Main::stopCapture)
            );

            // Notify Device Turned ON
            updateDeviceStatus(type, source.getName(), true);
            showDeviceNotification(type, source.getName(), true);

        } catch (Exception ex) {
            feedbackLabel.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 11px;");
            feedbackLabel.setText("Failed to start acquisition: " + ex.getMessage());
            startBtn.setDisable(false);
            sourceCombo.setDisable(false);
        }
    }

    private static void togglePause() {
        if (sensorManager.isPaused()) {
            sensorManager.resume();
            pauseBtn.setText("Ⅱ Pause");
            isSteppingOrInspecting = false;
            startChartRefreshTimer();
            if (playbackStatusLabel != null) {
                playbackStatusLabel.setText("● Live");
            }
            footerLabel.setText("Acquisition resumed...");
        } else {
            sensorManager.pause();
            pauseBtn.setText("▶ Resume");
            stopChartRefreshTimer();
            int count = sensorManager.getBuffer().size();
            double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
            if (rate <= 0) rate = 1.0;
            double totalDur = count / rate;
            currentPlaybackTime = totalDur;
            updatePlaybackUI(currentPlaybackTime, totalDur, "⏸ Paused");
            footerLabel.setText("Acquisition paused. " + count + " samples in buffer.");
        }
    }

    private static void stopCapture() {
        RealSignalSource activeSrc = sensorManager.getActiveSource();
        RealSourceType type = (activeSrc != null) ? activeSrc.getSourceType() : sourceCombo.getValue();
        String srcName = (activeSrc != null) ? activeSrc.getName() : (type != null ? type.getDisplayName() : "Device");
        boolean wasRunning = sensorManager.isAcquiring();

        sensorManager.stop();
        stopChartRefreshTimer();
        resetLiveTemperatureBadges();

        startBtn.setDisable(false);
        pauseBtn.setDisable(true);
        stopBtn.setDisable(true);
        sourceCombo.setDisable(false);
        vuMeter.setProgress(0.0);

        if (wasRunning) {
            updateDeviceStatus(type, srcName, false);
            showDeviceNotification(type, srcName, false);
        }

        int sampleCount = sensorManager.getBuffer().size();
        isSteppingOrInspecting = false;
        double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
        if (rate <= 0) rate = 1.0;
        double totalDur = sampleCount / rate;
        currentPlaybackTime = totalDur;

        if (sampleCount > 0) {
            publishBtn.setDisable(false);

            // Calculate and display statistics
            SignalStatistics stats = sensorManager.computeStatistics();
            updateStatisticsUI(stats);

            // Update chart with full or representative snapshot
            refreshChartSnapshot();
            updateSampleTableView();
            updatePlaybackUI(totalDur, totalDur, "■ Stopped");

            footerLabel.setText("Acquisition stopped. " + sampleCount + " samples acquired. Ready to publish or step.");
        } else {
            if (playbackStatusLabel != null) {
                playbackStatusLabel.setText("● Stopped");
            }
            footerLabel.setText("Acquisition stopped. No samples collected.");
        }
    }

    private static void clearAcquisition() {
        if (sensorManager.isAcquiring()) {
            stopCapture();
        }
        sensorManager.clear();
        chartSeries.getData().clear();
        sampleTableView.getItems().clear();
        updateStatisticsUI(SignalStatistics.EMPTY);
        resetLiveTemperatureBadges();
        publishBtn.setDisable(true);
        feedbackLabel.setText("");
        webcamThumbnail.setVisible(false);
        isSteppingOrInspecting = false;
        currentPlaybackTime = 0.0;
        if (playbackSlider != null) {
            playbackSlider.setValue(0.0);
            playbackSlider.setMax(10.0);
        }
        if (playbackStatusLabel != null) {
            playbackStatusLabel.setText("● Ready");
        }
        footerLabel.setText("Acquisition cleared. Buffer empty.");
    }

    private static RealSignalSource instantiateSource(RealSourceType type) throws Exception {
        return switch (type) {
            case MICROPHONE -> {
                String dev = micDeviceCombo != null ? micDeviceCombo.getValue() : "Default Microphone";
                int rate = micRateCombo != null ? micRateCombo.getValue() : 16000;
                int ch = (micChannelCombo != null && micChannelCombo.getValue().contains("2")) ? 2 : 1;
                double dur = parseDuration(micDurationCombo != null ? micDurationCombo.getValue() : "Continuous");
                yield new MicrophoneSignalSource(dev, rate, ch, 2048, dur);
            }
            case WEBCAM -> {
                int dev = webDeviceCombo != null ? webDeviceCombo.getValue() : 0;
                int w = 640, h = 480;
                if (webResCombo != null && webResCombo.getValue() != null) {
                    String[] parts = webResCombo.getValue().split("x");
                    w = Integer.parseInt(parts[0]);
                    h = Integer.parseInt(parts[1]);
                }
                int fps = webFpsCombo != null ? webFpsCombo.getValue() : 30;
                WebcamSignalSource.WebcamFeature feat = webFeatureCombo != null ? webFeatureCombo.getValue() : WebcamSignalSource.WebcamFeature.AVERAGE_BRIGHTNESS;
                yield new WebcamSignalSource(dev, w, h, fps, 0.0, feat);
            }
            case KEYBOARD -> {
                KeyboardSignalSource.KeyboardSignalMode mode = keyModeCombo != null ? keyModeCombo.getValue() : KeyboardSignalSource.KeyboardSignalMode.KEY_STATE;
                String filter = keyFilterCombo != null ? keyFilterCombo.getValue() : "ALL";
                int rate = keyRateCombo != null ? keyRateCombo.getValue() : 50;
                yield new KeyboardSignalSource(mode, filter, rate, 0.0);
            }
            case MOUSE -> {
                MouseSignalSource.MouseSignalMode mode = mouseModeCombo != null ? mouseModeCombo.getValue() : MouseSignalSource.MouseSignalMode.MOUSE_SPEED;
                int rate = mouseRateCombo != null ? mouseRateCombo.getValue() : 50;
                yield new MouseSignalSource(mode, rate, 0.0);
            }
            case TOUCHPAD -> new TouchpadSignalSource();
            case SERIAL -> {
                String port = serialPortCombo != null ? serialPortCombo.getValue() : "COM1";
                int baud = serialBaudCombo != null ? serialBaudCombo.getValue() : 9600;
                int parity = SerialPort.NO_PARITY;
                if (serialParityCombo != null && serialParityCombo.getValue().contains("Even")) parity = SerialPort.EVEN_PARITY;
                if (serialParityCombo != null && serialParityCombo.getValue().contains("Odd")) parity = SerialPort.ODD_PARITY;
                yield new SerialSignalSource(port, baud, 8, SerialPort.ONE_STOP_BIT, parity, 0, 50.0, unitField.getText(), 0.0);
            }
            case TCP_IP -> {
                String host = tcpHostField != null ? tcpHostField.getText() : "127.0.0.1";
                int port = 5000;
                try {
                    port = Integer.parseInt(tcpPortField.getText());
                } catch (Exception ignored) {
                }
                yield new TcpSignalSource(host, port, 3000, 50.0, unitField.getText(), 0.0);
            }
            case CSV_REPLAY -> {
                if (selectedCsvFile == null || !selectedCsvFile.exists()) {
                    throw new IllegalArgumentException("Please select a valid CSV file for replay.");
                }
                double speed = 1.0;
                if (csvSpeedCombo != null && csvSpeedCombo.getValue() != null) {
                    String s = csvSpeedCombo.getValue();
                    if (s.contains("0.25")) speed = 0.25;
                    else if (s.contains("0.5")) speed = 0.5;
                    else if (s.contains("2.0")) speed = 2.0;
                    else if (s.contains("5.0")) speed = 5.0;
                    else if (s.contains("Instant")) speed = 0.0;
                }
                yield new CsvReplaySignalSource(selectedCsvFile, speed, 100.0);
            }
            case TEMPERATURE_SENSOR -> {
                TemperatureSignalSource.SensorModel model = TemperatureSignalSource.SensorModel.SIMSENSOR_THERMAL_ZONE;
                double ambient = 25.0;
                try {
                    if (tempAmbientField != null) {
                        ambient = Double.parseDouble(tempAmbientField.getText().trim());
                    }
                } catch (Exception ignored) {
                }
                double heat = (tempHeatLoadSlider != null) ? tempHeatLoadSlider.getValue() : 15.0;
                double rate = (tempRateCombo != null && tempRateCombo.getValue() != null) ? tempRateCombo.getValue() : 10.0;
                TemperatureSignalSource.TemperatureUnit unit = (tempUnitCombo != null && tempUnitCombo.getValue() != null)
                        ? tempUnitCombo.getValue()
                        : TemperatureSignalSource.TemperatureUnit.CELSIUS;
                double dur = parseDuration(tempDurationCombo != null ? tempDurationCombo.getValue() : "Continuous");

                TemperatureSignalSource src = new TemperatureSignalSource(model, ambient, heat, rate, unit, dur);
                try {
                    if (tempThrottleField != null) src.setPassiveTripC(Double.parseDouble(tempThrottleField.getText().trim()));
                } catch (Exception ignored) {}
                try {
                    if (tempFanField != null) src.setActiveTripC(Double.parseDouble(tempFanField.getText().trim()));
                } catch (Exception ignored) {}
                try {
                    if (tempHotField != null) src.setHotTripC(Double.parseDouble(tempHotField.getText().trim()));
                } catch (Exception ignored) {}
                if (tempForceField != null && !tempForceField.getText().isBlank()) {
                    try {
                        double forced = Double.parseDouble(tempForceField.getText().trim());
                        src.setCurrentTempC(forced);
                    } catch (Exception ignored) {}
                }
                yield src;
            }
            case A2D_CONVERTER -> {
                int bits = (a2dSliderPane != null) ? a2dSliderPane.getBitDepth() : 8;
                float vMin = (a2dSliderPane != null) ? a2dSliderPane.getVMin() : 0.0f;
                float vMax = (a2dSliderPane != null) ? a2dSliderPane.getVMax() : 5.0f;
                float initV = (a2dSliderPane != null) ? a2dSliderPane.getVoltage() : 2.5f;
                double rate = (a2dRateCombo != null && a2dRateCombo.getValue() != null) ? a2dRateCombo.getValue() : 50.0;
                double dur = parseDuration(a2dDurationCombo != null ? a2dDurationCombo.getValue() : "Continuous");
                boolean digital = a2dOutputModeCombo != null
                        && a2dOutputModeCombo.getValue() != null
                        && a2dOutputModeCombo.getValue().contains("uint32");

                A2dSignalSource src = new A2dSignalSource(bits, vMin, vMax, initV, rate, dur, digital);
                if (a2dDriveModeCombo != null && a2dDriveModeCombo.getValue() != null) {
                    src.setDriveMode(a2dDriveModeCombo.getValue());
                }
                try {
                    if (a2dSineFreqField != null) {
                        src.setSineFrequencyHz(Double.parseDouble(a2dSineFreqField.getText().trim()));
                    }
                } catch (Exception ignored) {}
                yield src;
            }
            default -> new UnsupportedHardwareSource(type);
        };
    }

    private static double parseDuration(String durText) {
        if (durText == null || durText.contains("Continuous")) return 0.0;
        try {
            return Double.parseDouble(durText.replace("s", "").trim());
        } catch (Exception ignored) {
            return 0.0;
        }
    }

    // =========================================================================
    // Real-Time 60 FPS Rolling Chart Engine
    // =========================================================================

    private static void startChartRefreshTimer() {
        stopChartRefreshTimer();
        chartRefreshTimer = new AnimationTimer() {
            private long lastUpdate = 0;

            @Override
            public void handle(long now) {
                if (now - lastUpdate < 33_000_000L) { // Limit to ~30-40 Hz GUI redraw for optimal CPU
                    return;
                }
                lastUpdate = now;

                var buffer = sensorManager.getBuffer();
                int total = buffer.size();
                if (total == 0) return;

                double rate = sensorManager.getActiveSource().getSampleRate();
                double[] recent = buffer.getRecentSamples(MAX_CHART_POINTS);
                int startOffset = buffer.getRecentStartOffset(MAX_CHART_POINTS);

                ObservableList<XYChart.Data<Number, Number>> data = FXCollections.observableArrayList();
                for (int i = 0; i < recent.length; i++) {
                    double t = (startOffset + i) / rate;
                    data.add(new XYChart.Data<>(t, recent[i]));
                }
                chartSeries.setData(data);

                if (sourceCombo.getValue() == RealSourceType.TEMPERATURE_SENSOR) {
                    updateLiveTemperatureBadges();
                } else if (sourceCombo.getValue() == RealSourceType.A2D_CONVERTER
                        && sensorManager.getActiveSource() instanceof A2dSignalSource a2dSrc) {
                    var ring = a2dSrc.getRingBuffer();
                    if (a2dRingStatusLabel != null) {
                        a2dRingStatusLabel.setText(String.format(
                                Locale.ROOT,
                                "Ring Buffer (%s): %,d / %,d | Written: %,d | RAM: %,d B",
                                ring.isNativeBacked() ? "C++ Native" : "Java Fallback",
                                ring.size(), ring.capacity(), ring.totalWritten(), ring.memoryBytes()
                        ));
                    }
                    if (a2dSliderPane != null && a2dSrc.getDriveMode() == A2dSignalSource.InputDriveMode.ANALOG_SINE_TEST) {
                        a2dSliderPane.displayLiveTelemetry(a2dSrc.getLastQuantizedVoltage(), a2dSrc.getLastDigitalCode());
                    }
                }

                // Update basic live statistics
                if (recent.length > 0) {
                    double peak = 0;
                    for (double d : recent) {
                        double abs = Math.abs(d);
                        if (abs > peak) peak = abs;
                    }
                    statSamples.setText(String.format(Locale.ROOT, "%,d", total));
                    statDuration.setText(String.format(Locale.ROOT, "%.3f s", total / rate));
                    statRate.setText(String.format(Locale.ROOT, "%.0f Hz", rate));
                    statMax.setText(String.format(Locale.ROOT, "%.3f", peak));
                }

                if (playbackSlider != null && !playbackSlider.isValueChanging()) {
                    double dur = total / rate;
                    playbackSlider.setMax(dur > 0 ? dur : 10.0);
                    playbackSlider.setValue(dur);
                }
                if (playbackStatusLabel != null) {
                    playbackStatusLabel.setText(String.format(Locale.ROOT, "● Live: %.2f s", total / rate));
                }
            }
        };
        chartRefreshTimer.start();
    }

    // =========================================================================
    // Step Forward, Step Backward & Scrubbing Engine
    // =========================================================================

    private static double getSelectedStepSize() {
        if (stepSizeCombo == null || stepSizeCombo.getValue() == null) return 0.5;
        String s = stepSizeCombo.getValue();
        try {
            return Double.parseDouble(s.replace("s", "").trim());
        } catch (Exception e) {
            return 0.5;
        }
    }

    private static void stepBackward() {
        var buffer = sensorManager.getBuffer();
        int count = buffer.size();
        if (count == 0) {
            footerLabel.setText("No signal data in buffer to step through. Start acquisition first.");
            return;
        }

        double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
        if (rate <= 0) rate = 1.0;
        double totalDur = count / rate;
        double step = getSelectedStepSize();

        if (sensorManager.isAcquiring() && !sensorManager.isPaused()) {
            sensorManager.pause();
            if (pauseBtn != null) pauseBtn.setText("▶ Resume");
            stopChartRefreshTimer();
            isSteppingOrInspecting = true;
        }

        if (!isSteppingOrInspecting) {
            isSteppingOrInspecting = true;
            if (currentPlaybackTime <= 0.0 || currentPlaybackTime > totalDur) {
                currentPlaybackTime = totalDur;
            }
        }

        currentPlaybackTime = Math.max(0.0, currentPlaybackTime - step);
        renderWaveformAtTime(currentPlaybackTime);
        updatePlaybackUI(currentPlaybackTime, totalDur, "⏮ Stepped backward");
    }

    private static void stepForward() {
        var buffer = sensorManager.getBuffer();
        int count = buffer.size();
        if (count == 0) {
            footerLabel.setText("No signal data in buffer to step through. Start acquisition first.");
            return;
        }

        double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
        if (rate <= 0) rate = 1.0;
        double totalDur = count / rate;
        double step = getSelectedStepSize();

        if (sensorManager.isAcquiring() && !sensorManager.isPaused()) {
            sensorManager.pause();
            if (pauseBtn != null) pauseBtn.setText("▶ Resume");
            stopChartRefreshTimer();
            isSteppingOrInspecting = true;
        }

        if (!isSteppingOrInspecting) {
            isSteppingOrInspecting = true;
        }

        currentPlaybackTime = Math.min(totalDur, currentPlaybackTime + step);
        renderWaveformAtTime(currentPlaybackTime);
        updatePlaybackUI(currentPlaybackTime, totalDur, "⏭ Stepped forward");

        if (currentPlaybackTime >= totalDur && !sensorManager.isAcquiring()) {
            footerLabel.setText(String.format(Locale.ROOT, "✓ Reached end of buffer (%.2f s).", totalDur));
        }
    }

    private static void seekToTime(double time) {
        var buffer = sensorManager.getBuffer();
        int count = buffer.size();
        if (count == 0) return;

        double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
        if (rate <= 0) rate = 1.0;
        double totalDur = count / rate;

        if (sensorManager.isAcquiring() && !sensorManager.isPaused()) {
            sensorManager.pause();
            if (pauseBtn != null) pauseBtn.setText("▶ Resume");
            stopChartRefreshTimer();
        }
        isSteppingOrInspecting = true;
        currentPlaybackTime = Math.max(0.0, Math.min(totalDur, time));
        renderWaveformAtTime(currentPlaybackTime);
        updatePlaybackUI(currentPlaybackTime, totalDur, "Seek to");
    }

    private static void renderWaveformAtTime(double time) {
        var buffer = sensorManager.getBuffer();
        double[] all = buffer.toArray();
        if (all.length == 0) return;

        double rate = (sensorManager.getActiveSource() != null) ? sensorManager.getActiveSource().getSampleRate() : 1.0;
        if (rate <= 0) rate = 1.0;
        int targetCount = (int) Math.min(all.length, Math.max(1, Math.round(time * rate)));

        int step = Math.max(1, targetCount / MAX_CHART_POINTS);
        ObservableList<XYChart.Data<Number, Number>> data = FXCollections.observableArrayList();
        for (int i = 0; i < targetCount; i += step) {
            double t = i / rate;
            data.add(new XYChart.Data<>(t, all[i]));
        }
        if (targetCount > 0 && (targetCount - 1) % step != 0) {
            data.add(new XYChart.Data<>((targetCount - 1) / rate, all[targetCount - 1]));
        }
        chartSeries.setData(data);

        if (sampleTableView != null) {
            ObservableList<SampleRow> rows = FXCollections.observableArrayList();
            int displayCount = Math.min(targetCount, MAX_TABLE_PREVIEW);
            for (int i = 0; i < displayCount; i++) {
                double t = i / rate;
                rows.add(new SampleRow(i + 1, String.format(Locale.ROOT, "%.6f", t), String.format(Locale.ROOT, "%.4f", all[i])));
            }
            sampleTableView.setItems(rows);
        }
    }

    private static void updatePlaybackUI(double currentT, double totalDur, String action) {
        if (playbackSlider != null && !playbackSlider.isValueChanging()) {
            playbackSlider.setMax(totalDur > 0 ? totalDur : 10.0);
            playbackSlider.setValue(currentT);
        }
        if (playbackStatusLabel != null) {
            playbackStatusLabel.setText(String.format(Locale.ROOT, "%.2f s / %.2f s", currentT, totalDur));
        }
        footerLabel.setText(String.format(Locale.ROOT, "%s: %.2f s / %.2f s", action, currentT, totalDur));
    }

    private static void stopChartRefreshTimer() {
        if (chartRefreshTimer != null) {
            chartRefreshTimer.stop();
            chartRefreshTimer = null;
        }
    }

    private static void refreshChartSnapshot() {
        var buffer = sensorManager.getBuffer();
        double[] all = buffer.toArray();
        if (all.length == 0) return;

        double rate = sensorManager.getActiveSource().getSampleRate();
        int step = Math.max(1, all.length / MAX_CHART_POINTS);

        ObservableList<XYChart.Data<Number, Number>> data = FXCollections.observableArrayList();
        for (int i = 0; i < all.length; i += step) {
            double t = i / rate;
            data.add(new XYChart.Data<>(t, all[i]));
        }
        chartSeries.setData(data);
    }

    private static void updateSampleTableView() {
        var buffer = sensorManager.getBuffer();
        double[] samples = buffer.toArray();
        if (samples.length == 0) {
            sampleTableView.getItems().clear();
            return;
        }

        double rate = sensorManager.getActiveSource().getSampleRate();
        ObservableList<SampleRow> rows = FXCollections.observableArrayList();
        int displayCount = Math.min(samples.length, MAX_TABLE_PREVIEW);

        for (int i = 0; i < displayCount; i++) {
            double t = i / rate;
            rows.add(new SampleRow(i + 1, String.format(Locale.ROOT, "%.6f", t), String.format(Locale.ROOT, "%.4f", samples[i])));
        }
        sampleTableView.setItems(rows);
    }

    private static void updateStatisticsUI(SignalStatistics stats) {
        statMin.setText(String.format(Locale.ROOT, "%.3f", stats.min()));
        statMax.setText(String.format(Locale.ROOT, "%.3f", stats.max()));
        statMean.setText(String.format(Locale.ROOT, "%.3f", stats.mean()));
        statRms.setText(String.format(Locale.ROOT, "%.3f", stats.rms()));
        statStdDev.setText(String.format(Locale.ROOT, "%.3f", stats.stdDev()));
        statPeakToPeak.setText(String.format(Locale.ROOT, "%.3f", stats.peakToPeak()));
        statSamples.setText(String.format(Locale.ROOT, "%,d", stats.sampleCount()));
        statDuration.setText(String.format(Locale.ROOT, "%.3f s", stats.durationSec()));
        statRate.setText(String.format(Locale.ROOT, "%.0f Hz", stats.sampleRate()));
    }

    // =========================================================================
    // Registry Publishing
    // =========================================================================

    private static void publishSignalToRegistry() {
        try {
            String name = nameField.getText().trim();
            String unit = unitField.getText().trim();
            Signal signal = sensorManager.buildSignal(name, unit);

            SignalRegistry.add(Domain.SENSOR, Source.REAL, signal);

            // Free the acquisition buffer from RAM now that it is written to HDF5
            sensorManager.clear();

            feedbackLabel.setStyle("-fx-text-fill: #2ecc71; -fx-font-size: 11px;");
            feedbackLabel.setText("✓ Successfully published '" + signal.name() + "' directly to HDF5 (zero RAM footprint)!");
            openCompareBtn.setVisible(true);

            captureSequence++;
            nameField.setText(getPrefixForType(sensorManager.getActiveSource().getSourceType()) + " " + captureSequence);

        } catch (Exception ex) {
            feedbackLabel.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 11px;");
            feedbackLabel.setText("Publish error: " + ex.getMessage());
        }
    }

    private static void openCompareWindow() {
        var artList = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
        var realList = SignalRegistry.list(Domain.SENSOR, Source.REAL);

        Signal art = artList.isEmpty() ? null : artList.get(0);
        Signal real = realList.isEmpty() ? null : realList.get(realList.size() - 1);

        if (art != null && real != null) {
            UI_Signal_SensorCompare_Main.open(activeIde, art, real);
        } else {
            Alert alert = new Alert(AlertType.INFORMATION, "Please ensure at least one artificial and one real signal are in the registry.", ButtonType.OK);
            alert.initOwner(window);
            alert.showAndWait();
        }
    }

    private static void chooseCsvFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Recorded Signal CSV File");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("CSV / Text Files (*.csv, *.txt)", "*.csv", "*.txt"),
                new FileChooser.ExtensionFilter("All Files", "*.*")
        );

        File file = chooser.showOpenDialog(window);
        if (file != null) {
            try {
                var data = SignalCsvUtil.readFromCsv(file, 100.0);
                selectedCsvFile = file;
                csvPathLabel.setText(file.getName());
                csvInfoLabel.setText(String.format(Locale.ROOT, "%,d samples | %.2f s @ %.0f Hz",
                        data.sampleCount(), data.duration(), data.sampleRate()));
                startBtn.setDisable(false);
            } catch (Exception ex) {
                csvInfoLabel.setStyle("-fx-text-fill: #e74c3c; -fx-font-size: 11px;");
                csvInfoLabel.setText("Invalid CSV: " + ex.getMessage());
                startBtn.setDisable(true);
            }
        }
    }

    private static void refreshRegisteredSignalsTable() {
        var realList = SignalRegistry.list(Domain.SENSOR, Source.REAL);
        registeredSignalsList.setAll(realList);
    }

    private static String getPrefixForType(RealSourceType type) {
        return switch (type) {
            case MICROPHONE -> "Mic Acoustic";
            case WEBCAM -> "Webcam Optical";
            case KEYBOARD -> "Key Input";
            case MOUSE -> "Mouse Motion";
            case TOUCHPAD -> "Touchpad Trace";
            case SERIAL -> "Serial Hardware";
            case TCP_IP -> "Network TCP";
            case TEMPERATURE_SENSOR -> "Temperature";
            case A2D_CONVERTER -> "A2D ADC";
            case CSV_REPLAY -> "Replay Log";
            default -> "Sensor";
        };
    }

    private static void buildNotificationToast() {
        notificationToast = new StackPane();
        notificationToast.setPickOnBounds(false);
        notificationToast.setAlignment(Pos.BOTTOM_LEFT);
        notificationToast.setVisible(false);
        notificationToast.setOpacity(0.0);

        toastTitle = new Label();
        toastTitle.setStyle("-fx-font-size: 10px; -fx-font-weight: bold;");

        Button closeBtn = new Button("✕");
        closeBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-font-size: 8px; -fx-padding: 0 0 0 4; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> hideDeviceNotification());

        HBox cardRow = new HBox(4, toastTitle, closeBtn);
        cardRow.setAlignment(Pos.CENTER_LEFT);

        toastCard = new VBox(cardRow);
        toastCard.setAlignment(Pos.CENTER_LEFT);
        toastCard.setPadding(new Insets(2, 7, 2, 7));
        toastCard.setMaxHeight(22);
        toastCard.setMinWidth(Region.USE_PREF_SIZE);

        notificationToast.getChildren().add(toastCard);
    }

    private static void showDeviceNotification(RealSourceType type, String sourceName, boolean isTurnedOn) {
        if (notificationToast == null) return;

        Platform.runLater(() -> {
            if (currentToastAnimation != null) {
                currentToastAnimation.stop();
            }

            String deviceLabel;
            if (type == RealSourceType.MICROPHONE) {
                deviceLabel = "Mic";
            } else if (type == RealSourceType.WEBCAM) {
                deviceLabel = "Camera";
            } else if (type == RealSourceType.KEYBOARD) {
                deviceLabel = "Keyboard";
            } else if (type == RealSourceType.MOUSE) {
                deviceLabel = "Mouse";
            } else if (type != null) {
                deviceLabel = type.getDisplayName();
            } else {
                deviceLabel = (sourceName != null && !sourceName.isBlank()) ? sourceName : "Device";
            }

            String titleText = isTurnedOn
                    ? getSourceIcon(type) + " " + deviceLabel + " is activated"
                    : "🔴 " + deviceLabel + " is turn off";

            toastTitle.setText(titleText);

            if (isTurnedOn) {
                toastCard.setStyle(
                        "-fx-background-color: rgba(13, 40, 24, 0.94); "
                        + "-fx-border-color: #22c55e; "
                        + "-fx-border-width: 1; "
                        + "-fx-border-radius: 12; "
                        + "-fx-background-radius: 12; "
                        + "-fx-padding: 2 7 2 7; "
                        + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 6, 0, 0, 1);");
                toastTitle.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #4ade80;");
            } else {
                toastCard.setStyle(
                        "-fx-background-color: rgba(42, 15, 18, 0.94); "
                        + "-fx-border-color: #ef4444; "
                        + "-fx-border-width: 1; "
                        + "-fx-border-radius: 12; "
                        + "-fx-background-radius: 12; "
                        + "-fx-padding: 2 7 2 7; "
                        + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 6, 0, 0, 1);");
                toastTitle.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #f87171;");
            }

            notificationToast.setVisible(true);
            notificationToast.setOpacity(0.0);
            notificationToast.setTranslateX(-15);

            // Animate In: slide in from left (-15 to 0) + fade in (0.0 to 1.0)
            FadeTransition fadeIn = new FadeTransition(Duration.millis(180), notificationToast);
            fadeIn.setFromValue(0.0);
            fadeIn.setToValue(1.0);

            TranslateTransition slideIn = new TranslateTransition(Duration.millis(180), notificationToast);
            slideIn.setFromX(-15);
            slideIn.setToX(0);

            ParallelTransition showAnim = new ParallelTransition(fadeIn, slideIn);

            // Pause
            PauseTransition pause = new PauseTransition(Duration.millis(2500));

            // Animate Out: slide out to left (0 to -15) + fade out
            FadeTransition fadeOut = new FadeTransition(Duration.millis(200), notificationToast);
            fadeOut.setFromValue(1.0);
            fadeOut.setToValue(0.0);

            TranslateTransition slideOut = new TranslateTransition(Duration.millis(200), notificationToast);
            slideOut.setFromX(0);
            slideOut.setToX(-15);

            ParallelTransition hideAnim = new ParallelTransition(fadeOut, slideOut);
            hideAnim.setOnFinished(e -> notificationToast.setVisible(false));

            currentToastAnimation = new SequentialTransition(showAnim, pause, hideAnim);
            currentToastAnimation.play();
        });
    }

    private static void hideDeviceNotification() {
        if (currentToastAnimation != null) {
            currentToastAnimation.stop();
        }
        if (notificationToast != null) {
            FadeTransition fadeOut = new FadeTransition(Duration.millis(150), notificationToast);
            fadeOut.setFromValue(notificationToast.getOpacity());
            fadeOut.setToValue(0.0);
            fadeOut.setOnFinished(e -> notificationToast.setVisible(false));
            fadeOut.play();
        }
    }

    private static void updateDeviceStatus(RealSourceType type, String sourceName, boolean isTurnedOn) {
        if (deviceStatusBadge == null) return;
        Platform.runLater(() -> {
            String name = (sourceName != null && !sourceName.isBlank()) ? sourceName : (type != null ? type.getDisplayName() : "Device");
            if (isTurnedOn) {
                deviceStatusBadge.setText("● " + (type != null ? type.getDisplayName() : "Device") + " (ON)");
                deviceStatusBadge.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #2ecc71; -fx-background-color: rgba(46, 204, 113, 0.2); -fx-padding: 2 8 2 8; -fx-background-radius: 10; -fx-border-color: #2ecc71; -fx-border-radius: 10;");
            } else {
                deviceStatusBadge.setText("○ " + (type != null ? type.getDisplayName() : "Device") + " (OFF)");
                deviceStatusBadge.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #e74c3c; -fx-background-color: rgba(231, 76, 60, 0.15); -fx-padding: 2 8 2 8; -fx-background-radius: 10; -fx-border-color: #e74c3c; -fx-border-radius: 10;");
            }
        });
    }

    private static String getSourceIcon(RealSourceType type) {
        if (type == null) return "📡";
        return switch (type) {
            case MICROPHONE -> "🎙️";
            case WEBCAM -> "📷";
            case KEYBOARD -> "⌨️";
            case MOUSE -> "🖱️";
            case TOUCHPAD -> "📱";
            case SERIAL -> "🔌";
            case A2D_CONVERTER -> "🔌";
            case TCP_IP -> "🌐";
            case CSV_REPLAY -> "📁";
            default -> "📡";
        };
    }

    private static void applyWindowIcon(Stage stage) {
        try (InputStream in = UI_Signal_FeedReal_Main.class.getResourceAsStream(ICON_PATH)) {
            if (in != null) {
                Image icon = new Image(in);
                if (!icon.isError()) {
                    stage.getIcons().add(icon);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
