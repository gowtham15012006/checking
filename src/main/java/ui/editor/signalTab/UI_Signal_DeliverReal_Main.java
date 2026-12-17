package ui.editor.signalTab;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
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
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import ui.UI_Main;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.SignalRegistryListener;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.actuators.ActuatorDetector;
import ui.editor.signalTab.actuators.AudioActuatorOutput;
import ui.editor.signalTab.actuators.RealActuatorType;
import ui.editor.signalTab.actuators.SerialActuatorOutput;
import ui.editor.signalTab.real.SensorDetector;
import ui.editor.signalTab.real.SignalStatistics;
import ui.editor.signalTab.real.SourceAvailability;

/**
 * Production Deliver Real Actuator Output & Plant Ingestion Interface.
 *
 * <p>Delivers live physical drive signals to host sound hardware (Speakers/DACs),
 * real-time microphone passthrough loopbacks, and external serial microcontrollers.
 * Captures delivered waveforms into the project's standard {@link Signal} format and publishes
 * into {@code SignalRegistry.Domain.ACTUATOR / Source.REAL}, making them immediately available
 * for Actuator Compare, Analysis, and Control Verification.
 */
public final class UI_Signal_DeliverReal_Main {

    private static final String NAVY_BLUE = "#004073";
    private static final String FOOTER_GREY = "#d9dcdf";
    private static final String FOOTER_RULE = "#c2c7cc";
    private static final String ICON_PATH = "/icons/ic_18_nc.PNG";
    private static final String WINDOW_TITLE = "Deliver Real - Physical Actuator & Plant Drive";

    private static final int MAX_CHART_POINTS = 1000;
    private static final int MAX_TABLE_PREVIEW = 1000;

    private static Stage window;
    private static UI_Main activeIde;
    private static int deliverSequence = 1;

    // Actuator Engines
    private static final AudioActuatorOutput audioActuator = new AudioActuatorOutput();
    private static final SerialActuatorOutput serialActuator = new SerialActuatorOutput();

    // Chart & Live Visualizer
    private static AnimationTimer chartRefreshTimer;
    private static XYChart.Series<Number, Number> chartSeries;
    private static LineChart<Number, Number> liveChart;
    private static NumberAxis xAxis;
    private static NumberAxis yAxis;

    // UI Actuator Selection
    private static ComboBox<RealActuatorType> actuatorCombo;
    private static Label availabilityBadge;
    private static Label availabilityDesc;
    private static VBox dynamicConfigContainer;

    // Source Signal Selection from Registry
    private static ComboBox<Signal> sourceSignalCombo;
    private static final ObservableList<Signal> availableSignalsList = FXCollections.observableArrayList();

    // Controls Bar
    private static Button startBtn;
    private static Button pauseBtn;
    private static Button stopBtn;
    private static Button clearBtn;
    private static Button refreshDevicesBtn; 
    private static Label actuatorStatusBadge;

    // Audio Output Parameters
    private static ComboBox<String> speakerDeviceCombo;
    private static ComboBox<String> micInputCombo;
    private static ComboBox<Integer> sampleRateCombo;
    private static Slider volumeSlider;
    private static Label volumeLabel;
    private static CheckBox loopCheckBox;
    private static ProgressBar vuMeter;

    // Serial Parameters
    private static ComboBox<String> serialPortCombo;
    private static ComboBox<Integer> serialBaudCombo;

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

    // Registered Actuators Table
    private static TableView<Signal> registeredSignalsTable;
    private static final ObservableList<Signal> registeredSignalsList = FXCollections.observableArrayList();
    private static SignalRegistryListener registryListener;

    public record SampleRow(int index, String time, String value) {
    }

    private UI_Signal_DeliverReal_Main() {
    }

    /**
     * Opens the Deliver Real window.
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
        window.setMinWidth(1060);
        window.setMinHeight(720);
        window.initModality(Modality.NONE);

        applyWindowIcon(window);

        if (ide != null && ide.stage != null) {
            window.initOwner(ide.stage);
        }

        StackPane root = buildRoot();

        Scene scene = new Scene(root, 1140, 750);
        if (ide != null && ide.stage != null && ide.stage.getScene() != null) {
            scene.getStylesheets().addAll(ide.stage.getScene().getStylesheets());
        }

        window.setScene(scene);
        window.setOnHidden(event -> {
            stopDelivery();
            stopChartRefreshTimer();
            if (registryListener != null) {
                SignalRegistry.removeRegistryListener(registryListener);
            }
            window = null;
        });

        // Register listener to update candidate signals and registered table
        registryListener = new SignalRegistryListener() {
            @Override
            public void onSignalAdded(Domain domain, Source source, Signal signal) {
                Platform.runLater(() -> {
                    refreshAvailableSignalsCombo();
                    if (domain == Domain.ACTUATOR && source == Source.REAL) {
                        refreshRegisteredSignalsTable();
                    }
                });
            }

            @Override
            public void onSignalRemoved(Domain domain, Source source, Signal signal) {
                Platform.runLater(() -> {
                    refreshAvailableSignalsCombo();
                    if (domain == Domain.ACTUATOR && source == Source.REAL) {
                        refreshRegisteredSignalsTable();
                    }
                });
            }
        };
        SignalRegistry.addRegistryListener(registryListener);

        refreshAvailableSignalsCombo();
        refreshRegisteredSignalsTable();

        window.show();
        window.centerOnScreen();

        onActuatorSelected(RealActuatorType.MIC_TO_SPEAKER_PASSTHROUGH);
    }

    // =========================================================================
    // Layout Construction
    // =========================================================================

    private static StackPane buildRoot() {
        BorderPane layout = new BorderPane();

        // 1. Title Bar
        layout.setTop(buildTitleBar());

        // 2. Main Content Split Pane
        SplitPane splitPane = new SplitPane();
        splitPane.getItems().addAll(buildLeftControlPane(), buildRightVisualizerPane());
        splitPane.setDividerPositions(0.38);

        layout.setCenter(splitPane);

        // 3. Footer Bar
        layout.setBottom(buildFooterBar());

        StackPane root = new StackPane(layout);
        root.setStyle("-fx-background-color: #f8fafc;");
        return root;
    }

    private static HBox buildTitleBar() {
        Label icon = new Label("🔊");
        icon.setStyle("-fx-font-size: 16px; -fx-padding: 0 4 0 0;");

        Label title = new Label(WINDOW_TITLE);
        title.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        actuatorStatusBadge = new Label("● Standby");
        actuatorStatusBadge.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-color: #0f2c4c; -fx-background-radius: 10;");

        HBox titleBar = new HBox(8, icon, title, spacer, actuatorStatusBadge);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(8, 14, 8, 14));
        titleBar.setStyle("-fx-background-color: " + NAVY_BLUE + ";");
        return titleBar;
    }

    private static HBox buildFooterBar() {
        footerLabel = new Label("Ready to deliver actuator drives.");
        footerLabel.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");

        HBox footerBar = new HBox(footerLabel);
        footerBar.setAlignment(Pos.CENTER_LEFT);
        footerBar.setPadding(new Insets(5, 14, 5, 14));
        footerBar.setMinHeight(28);
        footerBar.setStyle("-fx-background-color: " + FOOTER_GREY + "; -fx-border-color: " + FOOTER_RULE + " transparent transparent transparent; -fx-border-width: 1 0 0 0;");
        return footerBar;
    }

    // =========================================================================
    // Left Control Pane: Mode Selection & Actuator Target Setup
    // =========================================================================

    private static ScrollPane buildLeftControlPane() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));
        container.setStyle("-fx-background-color: #f1f5f9;");

        // 1. Actuator Mode Selector Card
        VBox actuatorCard = buildActuatorSelectorCard();

        // 2. Signal Source Input Card (Registry Signals)
        VBox sourceSignalCard = buildSourceSignalCard();

        // 3. Dynamic Configuration Parameters Card
        dynamicConfigContainer = new VBox(8);

        // 4. Delivery Transport Controls (Start / Pause / Stop)
        VBox controlsCard = buildControlsCard();

        // 5. Registry Publishing Card
        VBox publishCard = buildPublishCard();

        container.getChildren().addAll(actuatorCard, sourceSignalCard, dynamicConfigContainer, controlsCard, publishCard);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
        return scroll;
    }

    private static VBox buildActuatorSelectorCard() {
        Label title = new Label("1. Physical Actuator & Mode Selection");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #004073;");

        actuatorCombo = new ComboBox<>(FXCollections.observableArrayList(RealActuatorType.values()));
        actuatorCombo.setMaxWidth(Double.MAX_VALUE);
        actuatorCombo.setValue(RealActuatorType.MIC_TO_SPEAKER_PASSTHROUGH);
        actuatorCombo.setOnAction(e -> onActuatorSelected(actuatorCombo.getValue()));

        availabilityBadge = new Label("Detecting...");
        availabilityBadge.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 4;");

        availabilityDesc = new Label();
        availabilityDesc.setWrapText(true);
        availabilityDesc.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #64748b;");

        HBox statusRow = new HBox(6, availabilityBadge, availabilityDesc);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(8, title, actuatorCombo, statusRow);
        card.setPadding(new Insets(10));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        return card;
    }

    private static VBox buildSourceSignalCard() {
        Label title = new Label("2. Drive Signal Source (SignalRegistry)");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #004073;");

        sourceSignalCombo = new ComboBox<>(availableSignalsList);
        sourceSignalCombo.setMaxWidth(Double.MAX_VALUE);
        sourceSignalCombo.setPromptText("Select Signal to Deliver (or Live Passthrough)");
        sourceSignalCombo.setOnAction(e -> onSourceSignalSelected(sourceSignalCombo.getValue()));

        Label note = new Label("Choose any SENSOR or ARTIFICIAL signal from project, or use Live Mic Passthrough.");
        note.setStyle("-fx-font-size: 10px; -fx-text-fill: #64748b;");
        note.setWrapText(true);

        VBox card = new VBox(6, title, sourceSignalCombo, note);
        card.setPadding(new Insets(10));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        return card;
    }

    private static VBox buildControlsCard() {
        Label title = new Label("3. Delivery Transport & Playback");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #004073;");

        startBtn = new Button("▶ Deliver / Stream");
        startBtn.setStyle("-fx-background-color: #10b981; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 6 12 6 12; -fx-background-radius: 4; -fx-cursor: hand;");
        startBtn.setOnAction(e -> startDelivery());

        pauseBtn = new Button("⏸ Pause");
        pauseBtn.setDisable(true);
        pauseBtn.setStyle("-fx-background-color: #f59e0b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 6 12 6 12; -fx-background-radius: 4; -fx-cursor: hand;");
        pauseBtn.setOnAction(e -> togglePauseDelivery());

        stopBtn = new Button("⏹ Stop");
        stopBtn.setDisable(true);
        stopBtn.setStyle("-fx-background-color: #ef4444; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 6 12 6 12; -fx-background-radius: 4; -fx-cursor: hand;");
        stopBtn.setOnAction(e -> stopDelivery());

        clearBtn = new Button("⟲ Clear");
        clearBtn.setStyle("-fx-background-color: #64748b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 6 12 6 12; -fx-background-radius: 4; -fx-cursor: hand;");
        clearBtn.setOnAction(e -> clearBuffer());

        refreshDevicesBtn = new Button("🔄");
        refreshDevicesBtn.setTooltip(new Tooltip("Rescan hardware audio output devices & serial ports"));
        refreshDevicesBtn.setOnAction(e -> onActuatorSelected(actuatorCombo.getValue()));

        HBox btnRow = new HBox(6, startBtn, pauseBtn, stopBtn, clearBtn, refreshDevicesBtn);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(8, title, btnRow);
        card.setPadding(new Insets(10));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        return card;
    }

    private static VBox buildPublishCard() {
        Label title = new Label("4. Publish Delivered Trace into Registry");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #004073;");

        nameField = new TextField("Speaker Audio Out " + deliverSequence);
        nameField.setPromptText("Actuator Signal Name");

        unitField = new TextField("mV");
        unitField.setPrefWidth(60);
        unitField.setPromptText("Unit");

        HBox metaRow = new HBox(6, nameField, unitField);
        HBox.setHgrow(nameField, Priority.ALWAYS);

        publishBtn = new Button("Publish to Registry (ACTUATOR / REAL)");
        publishBtn.setMaxWidth(Double.MAX_VALUE);
        publishBtn.setStyle("-fx-background-color: #004073; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11.5px; -fx-padding: 6 14 6 14; -fx-background-radius: 4; -fx-cursor: hand;");
        publishBtn.setOnAction(e -> publishDeliveredSignal());

        openCompareBtn = new Button("Compare with Artificial ➔");
        openCompareBtn.setStyle("-fx-background-color: #4f46e5; -fx-text-fill: white; -fx-font-weight: bold;");
        openCompareBtn.setOnAction(e -> openActuatorCompare());

        HBox actionRow = new HBox(8, openCompareBtn);

        feedbackLabel = new Label();
        feedbackLabel.setWrapText(true);

        VBox card = new VBox(8, title, metaRow, publishBtn, actionRow, feedbackLabel);
        card.setPadding(new Insets(10));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        return card;
    }

    // =========================================================================
    // Right Visualizer Pane: Rolling Oscilloscope, VU Meter, Statistics & Registry
    // =========================================================================

    private static VBox buildRightVisualizerPane() {
        VBox pane = new VBox(10);
        pane.setPadding(new Insets(12));
        pane.setStyle("-fx-background-color: white;");

        // 1. Chart Toolbar & View Toggles
        HBox chartToolbar = buildChartToolbar();

        // 2. Oscilloscope Chart / Sample Table Stack
        previewHost = new StackPane();
        VBox.setVgrow(previewHost, Priority.ALWAYS);

        buildOscilloscopeChart();
        buildSampleTableView();
        previewHost.getChildren().addAll(sampleTableView, liveChart);

        // 3. Statistics & Level Cards
        HBox statsAndVuBox = buildStatsAndVuBox();

        // 4. Published Actuator Signals Table
        VBox registryTableBox = buildRegisteredSignalsTable();

        pane.getChildren().addAll(chartToolbar, previewHost, statsAndVuBox, registryTableBox);
        return pane;
    }

    private static HBox buildChartToolbar() {
        Label chartTitle = new Label("Delivered Actuator Waveform (Physical Output Oscilloscope)");
        chartTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #1e293b;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        graphToggle = new ToggleButton("📈 Waveform");
        graphToggle.setSelected(true);
        tableToggle = new ToggleButton("📋 Values");
        ToggleGroup group = new ToggleGroup();
        graphToggle.setToggleGroup(group);
        tableToggle.setToggleGroup(group);

        graphToggle.setOnAction(e -> {
            liveChart.setVisible(true);
            sampleTableView.setVisible(false);
        });
        tableToggle.setOnAction(e -> {
            liveChart.setVisible(false);
            sampleTableView.setVisible(true);
            updateSampleTableView();
        });

        HBox toggles = new HBox(4, graphToggle, tableToggle);

        HBox bar = new HBox(10, chartTitle, spacer, toggles);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private static void buildOscilloscopeChart() {
        xAxis = new NumberAxis();
        xAxis.setLabel("Delivered Time (s)");
        xAxis.setAutoRanging(true);

        yAxis = new NumberAxis();
        yAxis.setLabel("Physical Output Drive (mV / V)");
        yAxis.setAutoRanging(true);

        liveChart = new LineChart<>(xAxis, yAxis);
        liveChart.setAnimated(false);
        liveChart.setCreateSymbols(false);
        liveChart.setLegendVisible(false);
        liveChart.setTitle(null);

        chartSeries = new XYChart.Series<>();
        liveChart.getData().add(chartSeries);
    }

    private static void buildSampleTableView() {
        sampleTableView = new TableView<>();
        sampleTableView.setVisible(false);

        TableColumn<SampleRow, Number> colIdx = new TableColumn<>("#");
        colIdx.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().index()));
        colIdx.setPrefWidth(50);

        TableColumn<SampleRow, String> colTime = new TableColumn<>("Time (s)");
        colTime.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().time()));
        colTime.setPrefWidth(120);

        TableColumn<SampleRow, String> colVal = new TableColumn<>("Delivered Value");
        colVal.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().value()));
        colVal.setPrefWidth(150);

        sampleTableView.getColumns().addAll(colIdx, colTime, colVal);
    }

    private static HBox buildStatsAndVuBox() {
        // VU Power Meter
        Label vuLabel = new Label("Actuator Level / VU:");
        vuLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
        vuMeter = new ProgressBar(0.0);
        vuMeter.setPrefWidth(140);
        vuMeter.setStyle("-fx-accent: #10b981;");

        VBox vuBox = new VBox(4, vuLabel, vuMeter);
        vuBox.setAlignment(Pos.CENTER_LEFT);
        vuBox.setPadding(new Insets(6, 12, 6, 12));
        vuBox.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 4; -fx-background-radius: 4;");

        // Statistics Grid
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(4);

        statMin = makeStatValue();
        statMax = makeStatValue();
        statMean = makeStatValue();
        statRms = makeStatValue();
        statStdDev = makeStatValue();
        statPeakToPeak = makeStatValue();
        statSamples = makeStatValue();
        statDuration = makeStatValue();
        statRate = makeStatValue();

        grid.add(makeStatLabel("Min:"), 0, 0);
        grid.add(statMin, 1, 0);
        grid.add(makeStatLabel("Max:"), 2, 0);
        grid.add(statMax, 3, 0);
        grid.add(makeStatLabel("RMS:"), 4, 0);
        grid.add(statRms, 5, 0);

        grid.add(makeStatLabel("Mean:"), 0, 1);
        grid.add(statMean, 1, 1);
        grid.add(makeStatLabel("Peak-Peak:"), 2, 1);
        grid.add(statPeakToPeak, 3, 1);
        grid.add(makeStatLabel("Samples:"), 4, 1);
        grid.add(statSamples, 5, 1);

        grid.add(makeStatLabel("Duration:"), 0, 2);
        grid.add(statDuration, 1, 2);
        grid.add(makeStatLabel("Rate:"), 2, 2);
        grid.add(statRate, 3, 2);

        VBox statsCard = new VBox(grid);
        statsCard.setPadding(new Insets(6, 12, 6, 12));
        statsCard.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 4; -fx-background-radius: 4;");
        HBox.setHgrow(statsCard, Priority.ALWAYS);

        HBox row = new HBox(10, vuBox, statsCard);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label makeStatLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size: 10px; -fx-text-fill: #64748b; -fx-font-weight: bold;");
        return l;
    }

    private static Label makeStatValue() {
        Label l = new Label("-");
        l.setStyle("-fx-font-size: 10px; -fx-text-fill: #0f172a; -fx-font-weight: bold;");
        return l;
    }

    private static VBox buildRegisteredSignalsTable() {
        Label title = new Label("Published Real Actuator Signals (SignalRegistry.Domain.ACTUATOR / Source.REAL)");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #004073;");

        registeredSignalsTable = new TableView<>(registeredSignalsList);
        registeredSignalsTable.setPrefHeight(130);

        TableColumn<Signal, String> colName = new TableColumn<>("Signal Name");
        colName.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().name()));
        colName.setPrefWidth(220);

        TableColumn<Signal, Number> colSamples = new TableColumn<>("Samples");
        colSamples.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().length()));
        colSamples.setPrefWidth(90);

        TableColumn<Signal, String> colRate = new TableColumn<>("Sample Rate");
        colRate.setCellValueFactory(d -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%.0f Hz", d.getValue().sampleRate())));
        colRate.setPrefWidth(100);

        TableColumn<Signal, String> colUnit = new TableColumn<>("Unit");
        colUnit.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().unit()));
        colUnit.setPrefWidth(60);

        TableColumn<Signal, Void> colAction = new TableColumn<>("Action");
        colAction.setPrefWidth(80);
        colAction.setCellFactory(param -> new javafx.scene.control.TableCell<>() {
            private final Button delBtn = new Button("🗑");
            {
                delBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #ef4444; -fx-cursor: hand;");
                delBtn.setOnAction(e -> {
                    Signal sig = getTableView().getItems().get(getIndex());
                    SignalRegistry.remove(Domain.ACTUATOR, Source.REAL, sig);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : delBtn);
            }
        });

        registeredSignalsTable.getColumns().addAll(colName, colSamples, colRate, colUnit, colAction);

        registeredSignalsTable.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                Signal sel = registeredSignalsTable.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    SignalRegistry.remove(Domain.ACTUATOR, Source.REAL, sel);
                    event.consume();
                }
            }
        });

        ContextMenu contextMenu = new ContextMenu();
        MenuItem delItem = new MenuItem("Delete Signal");
        delItem.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold;");
        delItem.setOnAction(e -> {
            Signal sel = registeredSignalsTable.getSelectionModel().getSelectedItem();
            if (sel != null) {
                SignalRegistry.remove(Domain.ACTUATOR, Source.REAL, sel);
            }
        });
        contextMenu.getItems().add(delItem);
        registeredSignalsTable.setContextMenu(contextMenu);

        VBox box = new VBox(6, title, registeredSignalsTable);
        return box;
    }

    // =========================================================================
    // Dynamic Configuration Form based on Selected Actuator Type
    // =========================================================================

    private static void onActuatorSelected(RealActuatorType type) {
        dynamicConfigContainer.getChildren().clear();

        SourceAvailability avail = ActuatorDetector.detect(type);
        availabilityBadge.setText(avail.status().getLabel());
        availabilityDesc.setText(avail.message());

        if (avail.status() == SourceAvailability.Status.AVAILABLE) {
            availabilityBadge.setStyle("-fx-background-color: #dcfce7; -fx-text-fill: #166534; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 2 6 2 6; -fx-background-radius: 4;");
        } else {
            availabilityBadge.setStyle("-fx-background-color: #fee2e2; -fx-text-fill: #991b1b; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 2 6 2 6; -fx-background-radius: 4;");
        }

        switch (type) {
            case MIC_TO_SPEAKER_PASSTHROUGH -> buildMicPassthroughConfig(avail);
            case SPEAKER_PLAYBACK -> buildSpeakerPlaybackConfig(avail);
            case SERIAL_ACTUATOR, PWM_MOTOR_DRIVE -> buildSerialActuatorConfig(avail);
            case TCP_ACTUATOR -> buildTcpActuatorConfig();
            case CSV_ACTUATOR_STREAM -> buildCsvActuatorConfig();
        }

        unitField.setText(type.getDefaultUnit());
        nameField.setText(type.getDisplayName().replace(" Output", "") + " Out " + deliverSequence);
    }

    private static void buildMicPassthroughConfig(SourceAvailability avail) {
        Label title = new Label("Physical Audio DAC & Mic Loopback Settings");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        // Speaker Output Line
        List<String> outputDevices = avail.detectedDevices().isEmpty() ? List.of("Default Speaker Output") : avail.detectedDevices();
        speakerDeviceCombo = new ComboBox<>(FXCollections.observableArrayList(outputDevices));
        speakerDeviceCombo.setValue(outputDevices.get(0));
        speakerDeviceCombo.setMaxWidth(Double.MAX_VALUE);

        // Mic Input Line
        SourceAvailability micAvail = SensorDetector.detectMicrophones();
        List<String> inputDevices = micAvail.detectedDevices().isEmpty() ? List.of("Default Microphone") : micAvail.detectedDevices();
        micInputCombo = new ComboBox<>(FXCollections.observableArrayList(inputDevices));
        micInputCombo.setValue(inputDevices.get(0));
        micInputCombo.setMaxWidth(Double.MAX_VALUE);

        // Volume Gain Slider
        volumeSlider = new Slider(0.0, 3.0, 1.0);
        volumeLabel = new Label("100%");
        volumeLabel.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold;");
        volumeSlider.valueProperty().addListener((obs, oldV, newV) -> {
            volumeLabel.setText(String.format(Locale.ROOT, "%.0f%%", newV.doubleValue() * 100.0));
            audioActuator.setVolumeGain(newV.doubleValue());
        });

        HBox volRow = new HBox(6, new Label("Volume Gain:"), volumeSlider, volumeLabel);
        volRow.setAlignment(Pos.CENTER_LEFT);

        // Sample Rate
        sampleRateCombo = new ComboBox<>(FXCollections.observableArrayList(8000, 16000, 44100, 48000));
        sampleRateCombo.setValue(16000);

        HBox rateRow = new HBox(6, new Label("Sample Rate:"), sampleRateCombo);
        rateRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(6, title,
                new Label("Output Speaker Line:"), speakerDeviceCombo,
                new Label("Input Microphone Line:"), micInputCombo,
                volRow, rateRow);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        dynamicConfigContainer.getChildren().add(card);
    }

    private static void buildSpeakerPlaybackConfig(SourceAvailability avail) {
        Label title = new Label("Audio DAC Output & Playback Settings");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        List<String> outputDevices = avail.detectedDevices().isEmpty() ? List.of("Default Speaker Output") : avail.detectedDevices();
        speakerDeviceCombo = new ComboBox<>(FXCollections.observableArrayList(outputDevices));
        speakerDeviceCombo.setValue(outputDevices.get(0));
        speakerDeviceCombo.setMaxWidth(Double.MAX_VALUE);

        volumeSlider = new Slider(0.0, 3.0, 1.0);
        volumeLabel = new Label("100%");
        volumeLabel.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold;");
        volumeSlider.valueProperty().addListener((obs, oldV, newV) -> {
            volumeLabel.setText(String.format(Locale.ROOT, "%.0f%%", newV.doubleValue() * 100.0));
            audioActuator.setVolumeGain(newV.doubleValue());
        });

        loopCheckBox = new CheckBox("Loop Playback Continuously");
        loopCheckBox.setSelected(true);
        loopCheckBox.selectedProperty().addListener((obs, oldV, newV) -> audioActuator.setLoopPlayback(newV));

        HBox volRow = new HBox(6, new Label("Volume:"), volumeSlider, volumeLabel);
        volRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(6, title, new Label("Speaker Output:"), speakerDeviceCombo, volRow, loopCheckBox);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        dynamicConfigContainer.getChildren().add(card);
    }

    private static void buildSerialActuatorConfig(SourceAvailability avail) {
        Label title = new Label("Serial / COM Microcontroller Actuator Drive");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        List<String> ports = avail.detectedDevices().isEmpty() ? List.of("COM1") : avail.detectedDevices();
        serialPortCombo = new ComboBox<>(FXCollections.observableArrayList(ports));
        serialPortCombo.setValue(ports.get(0));
        serialPortCombo.setMaxWidth(Double.MAX_VALUE);

        serialBaudCombo = new ComboBox<>(FXCollections.observableArrayList(9600, 19200, 38400, 57600, 115200));
        serialBaudCombo.setValue(115200);

        VBox card = new VBox(6, title, new Label("Port:"), serialPortCombo, new Label("Baud Rate:"), serialBaudCombo);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        dynamicConfigContainer.getChildren().add(card);
    }

    private static void buildTcpActuatorConfig() {
        Label title = new Label("TCP/IP Remote Actuator Drive Stream");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        TextField hostField = new TextField("127.0.0.1");
        TextField portField = new TextField("8080");

        VBox card = new VBox(6, title, new Label("Host:"), hostField, new Label("Port:"), portField);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        dynamicConfigContainer.getChildren().add(card);
    }

    private static void buildCsvActuatorConfig() {
        Label title = new Label("Recorded Drive File Stream");
        title.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        Button selectFileBtn = new Button("Select CSV Drive File...");
        Label pathLabel = new Label("No file chosen");
        pathLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #64748b;");

        VBox card = new VBox(6, title, selectFileBtn, pathLabel);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #cbd5e1; -fx-border-radius: 6;");
        dynamicConfigContainer.getChildren().add(card);
    }

    private static void onSourceSignalSelected(Signal signal) {
        if (signal != null) {
            audioActuator.setSignalToDeliver(signal);
            serialActuator.setSignalToTransmit(signal);
            unitField.setText(signal.unit());
            nameField.setText("Delivered " + signal.name());
        }
    }

    private static void refreshAvailableSignalsCombo() {
        List<Signal> all = new ArrayList<>();
        all.addAll(SignalRegistry.list(Domain.SENSOR, Source.REAL));
        all.addAll(SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL));
        all.addAll(SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL));
        availableSignalsList.setAll(all);
    }

    // =========================================================================
    // Actuator Delivery Lifecycle (Start / Pause / Stop / Clear)
    // =========================================================================

    private static void startDelivery() {
        try {
            RealActuatorType type = actuatorCombo.getValue();
            if (type == RealActuatorType.MIC_TO_SPEAKER_PASSTHROUGH) {
                audioActuator.setDeliveryMode(AudioActuatorOutput.DeliveryMode.LIVE_MIC_PASSTHROUGH);
                if (speakerDeviceCombo != null) audioActuator.setTargetSpeakerDevice(speakerDeviceCombo.getValue());
                if (micInputCombo != null) audioActuator.setTargetMicDevice(micInputCombo.getValue());
                if (sampleRateCombo != null && sampleRateCombo.getValue() != null) audioActuator.setSampleRate(sampleRateCombo.getValue());
                if (volumeSlider != null) audioActuator.setVolumeGain(volumeSlider.getValue());
                audioActuator.start();
            } else if (type == RealActuatorType.SPEAKER_PLAYBACK) {
                Signal sig = sourceSignalCombo.getValue();
                if (sig == null && !availableSignalsList.isEmpty()) {
                    sig = availableSignalsList.stream()
                            .filter(s -> !s.isSample())
                            .reduce((first, second) -> second)
                            .orElse(availableSignalsList.get(0));
                    sourceSignalCombo.setValue(sig);
                }
                if (sig == null) {
                    throw new IllegalStateException("Please select a candidate Signal to deliver through the speakers.");
                }
                audioActuator.setDeliveryMode(AudioActuatorOutput.DeliveryMode.SIGNAL_PLAYBACK);
                audioActuator.setSignalToDeliver(sig);
                if (speakerDeviceCombo != null) audioActuator.setTargetSpeakerDevice(speakerDeviceCombo.getValue());
                if (volumeSlider != null) audioActuator.setVolumeGain(volumeSlider.getValue());
                if (loopCheckBox != null) audioActuator.setLoopPlayback(loopCheckBox.isSelected());
                audioActuator.start();
            } else if (type == RealActuatorType.SERIAL_ACTUATOR || type == RealActuatorType.PWM_MOTOR_DRIVE) {
                Signal sig = sourceSignalCombo.getValue();
                if (sig == null && !availableSignalsList.isEmpty()) {
                    sig = availableSignalsList.get(0);
                }
                if (sig == null) {
                    throw new IllegalStateException("Please select a candidate Signal to transmit to the serial actuator.");
                }
                String port = serialPortCombo != null ? serialPortCombo.getValue().split(" ")[0] : "COM1";
                int baud = serialBaudCombo != null ? serialBaudCombo.getValue() : 115200;
                serialActuator.setPortName(port);
                serialActuator.setBaudRate(baud);
                serialActuator.setSignalToTransmit(sig);
                serialActuator.start();
            }

            startBtn.setDisable(true);
            pauseBtn.setDisable(false);
            stopBtn.setDisable(false);
            actuatorCombo.setDisable(true);
            actuatorStatusBadge.setText("● DELIVERING");
            actuatorStatusBadge.setStyle("-fx-text-fill: #10b981; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-color: #064e3b; -fx-background-radius: 10;");

            startChartRefreshTimer();
            footerLabel.setText("Active delivery in progress. Audio streaming to physical speakers/DAC.");

        } catch (Exception ex) {
            Alert alert = new Alert(AlertType.ERROR, "Delivery start error: " + ex.getMessage(), ButtonType.OK);
            alert.initOwner(window);
            alert.showAndWait();
        }
    }

    private static void togglePauseDelivery() {
        if (audioActuator.isRunning()) {
            if (audioActuator.isPaused()) {
                audioActuator.resume();
                pauseBtn.setText("⏸ Pause");
                actuatorStatusBadge.setText("● DELIVERING");
                actuatorStatusBadge.setStyle("-fx-text-fill: #10b981; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-color: #064e3b; -fx-background-radius: 10;");
            } else {
                audioActuator.pause();
                pauseBtn.setText("▶ Resume");
                actuatorStatusBadge.setText("● PAUSED");
                actuatorStatusBadge.setStyle("-fx-text-fill: #f59e0b; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-color: #78350f; -fx-background-radius: 10;");
            }
        }
    }

    private static void stopDelivery() {
        audioActuator.stop();
        serialActuator.stop();
        stopChartRefreshTimer();

        startBtn.setDisable(false);
        pauseBtn.setDisable(true);
        stopBtn.setDisable(true);
        actuatorCombo.setDisable(false);
        actuatorStatusBadge.setText("● Standby");
        actuatorStatusBadge.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 8 2 8; -fx-background-color: #0f2c4c; -fx-background-radius: 10;");

        refreshChartSnapshot();
        updateSampleTableView();
        footerLabel.setText("Delivery stopped. Delivered signal captured in buffer and ready to publish.");
    }

    private static void clearBuffer() {
        stopDelivery();
        audioActuator.getBuffer().clear();
        serialActuator.getBuffer().clear();
        chartSeries.getData().clear();
        sampleTableView.getItems().clear();
        vuMeter.setProgress(0.0);
        resetStats();
        footerLabel.setText("Buffer cleared.");
    }

    private static void resetStats() {
        statMin.setText("-");
        statMax.setText("-");
        statMean.setText("-");
        statRms.setText("-");
        statStdDev.setText("-");
        statPeakToPeak.setText("-");
        statSamples.setText("-");
        statDuration.setText("-");
        statRate.setText("-");
    }

    // =========================================================================
    // Chart Refresh Engine & Visualizer
    // =========================================================================

    private static void startChartRefreshTimer() {
        stopChartRefreshTimer();
        chartRefreshTimer = new AnimationTimer() {
            private long lastUpdate = 0;

            @Override
            public void handle(long now) {
                if (now - lastUpdate < 33_000_000L) return; // ~30-40 Hz GUI update
                lastUpdate = now;

                var buffer = (actuatorCombo.getValue() == RealActuatorType.SERIAL_ACTUATOR || actuatorCombo.getValue() == RealActuatorType.PWM_MOTOR_DRIVE)
                        ? serialActuator.getBuffer()
                        : audioActuator.getBuffer();

                int total = buffer.size();
                if (total == 0) return;

                double rate = audioActuator.getSampleRate();
                double[] recent = buffer.getRecentSamples(MAX_CHART_POINTS);
                int startOffset = buffer.getRecentStartOffset(MAX_CHART_POINTS);

                ObservableList<XYChart.Data<Number, Number>> data = FXCollections.observableArrayList();
                for (int i = 0; i < recent.length; i++) {
                    double t = (startOffset + i) / rate;
                    data.add(new XYChart.Data<>(t, recent[i]));
                }
                chartSeries.setData(data);

                // Update Statistics and VU Level Meter
                if (recent.length > 0) {
                    double maxAbs = 0.0;
                    double sumSq = 0.0;
                    for (double v : recent) {
                        if (Math.abs(v) > maxAbs) maxAbs = Math.abs(v);
                        sumSq += v * v;
                    }
                    double rms = Math.sqrt(sumSq / recent.length);
                    double vu = Math.min(1.0, rms / 1000.0);
                    vuMeter.setProgress(vu);

                    SignalStatistics stats = SignalStatistics.calculate(buffer.toArray(), rate);
                    updateStatisticsUI(stats);
                }
            }
        };
        chartRefreshTimer.start();
    }

    private static void stopChartRefreshTimer() {
        if (chartRefreshTimer != null) {
            chartRefreshTimer.stop();
            chartRefreshTimer = null;
        }
    }

    private static void refreshChartSnapshot() {
        var buffer = audioActuator.getBuffer();
        double[] all = buffer.toArray();
        if (all.length == 0) return;

        double rate = audioActuator.getSampleRate();
        int step = Math.max(1, all.length / MAX_CHART_POINTS);

        ObservableList<XYChart.Data<Number, Number>> data = FXCollections.observableArrayList();
        for (int i = 0; i < all.length; i += step) {
            double t = i / rate;
            data.add(new XYChart.Data<>(t, all[i]));
        }
        chartSeries.setData(data);
    }

    private static void updateSampleTableView() {
        var buffer = audioActuator.getBuffer();
        double[] samples = buffer.toArray();
        if (samples.length == 0) {
            sampleTableView.getItems().clear();
            return;
        }

        double rate = audioActuator.getSampleRate();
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
    // Registry Publishing & CSV Export
    // =========================================================================

    private static void publishDeliveredSignal() {
        try {
            var buffer = audioActuator.getBuffer();
            double[] samples = buffer.toArray();
            if (samples.length == 0) {
                throw new IllegalStateException("Cannot publish an empty buffer. Please deliver an actuator signal first.");
            }

            String name = nameField.getText().trim();
            String unit = unitField.getText().trim();
            double rate = audioActuator.getSampleRate();

            Signal signal = new Signal(name, rate, samples, unit, false);
            SignalRegistry.add(Domain.ACTUATOR, Source.REAL, signal);

            feedbackLabel.setStyle("-fx-text-fill: #166534; -fx-font-size: 11px; -fx-font-weight: bold;");
            feedbackLabel.setText("✓ Published '" + signal.name() + "' into SignalRegistry (Domain: ACTUATOR, Source: REAL)");

            deliverSequence++;
            nameField.setText(actuatorCombo.getValue().getDisplayName().replace(" Output", "") + " Out " + deliverSequence);

        } catch (Exception ex) {
            feedbackLabel.setStyle("-fx-text-fill: #991b1b; -fx-font-size: 11px; -fx-font-weight: bold;");
            feedbackLabel.setText("Publish error: " + ex.getMessage());
        }
    }

    private static void openActuatorCompare() {
        var artList = SignalRegistry.list(Domain.ACTUATOR, Source.ARTIFICIAL);
        var realList = SignalRegistry.list(Domain.ACTUATOR, Source.REAL);

        Signal art = artList.isEmpty() ? null : artList.get(0);
        Signal real = realList.isEmpty() ? null : realList.get(realList.size() - 1);

        if (art != null && real != null) {
            UI_Signal_ActuatorCompare_Main.open(activeIde, art, real);
        } else {
            Alert alert = new Alert(AlertType.INFORMATION, "Please ensure at least one artificial actuator signal and one real delivered signal are in the registry.", ButtonType.OK);
            alert.initOwner(window);
            alert.showAndWait();
        }
    }

    private static void refreshRegisteredSignalsTable() {
        var realList = SignalRegistry.list(Domain.ACTUATOR, Source.REAL);
        registeredSignalsList.setAll(realList);
    }

    private static void applyWindowIcon(Stage stage) {
        try (InputStream in = UI_Signal_DeliverReal_Main.class.getResourceAsStream(ICON_PATH)) {
            if (in == null) return;
            Image icon = new Image(in);
            if (!icon.isError()) {
                stage.getIcons().add(icon);
            }
        } catch (Exception ignored) {
        }
    }
}
