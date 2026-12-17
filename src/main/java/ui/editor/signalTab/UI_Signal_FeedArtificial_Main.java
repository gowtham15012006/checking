package ui.editor.signalTab;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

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
import javafx.scene.control.Label;
import javafx.scene.control.ContextMenu;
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
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import ui.UI_Main;
import ui.editor.signalTab.SignalRegistry.Domain;
import ui.editor.signalTab.SignalRegistry.Signal;
import ui.editor.signalTab.SignalRegistry.SignalRegistryListener;
import ui.editor.signalTab.SignalRegistry.Source;
import ui.editor.signalTab.generators.ArtificialSignalGenerator;
import ui.editor.signalTab.generators.ArtificialSignalGenerator.GeneratedSignalResult;
import ui.editor.signalTab.generators.FormulaParser;
import ui.editor.signalTab.generators.SignalCsvUtil;
import ui.editor.signalTab.generators.CustomOption;
import ui.editor.signalTab.generators.CsvOption;
import ui.editor.signalTab.generators.NoiseOption;
import ui.editor.signalTab.generators.WaveOption;
import ui.editor.signalTab.generators.SignalParameters;
import ui.editor.signalTab.generators.SignalType;
import ui.editor.signalTab.nativebridge.AdcDacSliderPane;
import ui.editor.signalTab.nativebridge.NativeSignalBridge;
import ui.managers.TerminalManager;

/**
 * Feed Artificial window, opened from the Sensors ribbon band.
 *
 * <p>Provides a comprehensive graphical interface for configuring, synthesizing,
 * previewing, inspecting, and managing artificial sensor signals across 11 signal types:
 * <ul>
 *   <li>1. Sine Wave</li>
 *   <li>2. Square Wave</li>
 *   <li>3. Triangle Wave</li>
 *   <li>4. Sawtooth Wave</li>
 *   <li>5. Constant Signal</li>
 *   <li>6. Step Signal</li>
 *   <li>7. Ramp Signal</li>
 *   <li>8. Random Signal</li>
 *   <li>9. Gaussian Noise</li>
 *   <li>10. Custom Formula</li>
 *   <li>11. CSV / File Replay</li>
 * </ul>
 *
 * <p>Supports both instant preview and live animated real-time feeding movement across
 * the configured duration time.
 */
public final class UI_Signal_FeedArtificial_Main {

    private static final String NAVY_BLUE = "#004073";
    private static final String FOOTER_GREY = "#d9dcdf";
    private static final String FOOTER_RULE = "#c2c7cc";
    private static final String ICON_PATH = "/icons/ic_18_nc.PNG";
    private static final String WINDOW_TITLE = "Feed Artificial - Signal Generator";

    private static final int MAX_CHART_POINTS = 1500;
    private static final int MAX_TABLE_PREVIEW = 1000;

    private static Stage window;
    private static UI_Main activeIde;

    // Active state
    private static final SignalParameters activeParams = new SignalParameters();
    private static GeneratedSignalResult lastResult = null;
    private static Signal lastGeneratedSignal = null;
    private static int signalNameCounter = 1;

    // Live Feed & Playback Animation Engine
    private static AnimationTimer liveFeedTimer;
    private static long liveFeedStartNano;
    private static boolean isLiveFeeding = false;
    private static boolean isPaused = false;
    private static double currentPlaybackTime = 0.0;
    private static Button generateBtnRef;
    private static ComboBox<String> speedCombo;
    private static ProgressBar feedProgressBar;
    private static Label liveFeedStatusLabel;
    private static Button stepBackBtn;
    private static Button playPauseBtn;
    private static Button stepFwdBtn;
    private static ComboBox<String> stepSizeCombo;
    private static Slider playbackSlider;
    private static XYChart.Series<Number, Number> liveSeries;

    // Left Config Controls
    private static ComboBox<SignalType> typeCombo;
    private static TextField nameField;
    private static TextField unitField;
    private static ComboBox<String> rateCombo;
    private static TextField durationField;
    private static Label samplesCountLabel;
    private static VBox dynamicParamsContainer;
    private static Label statusBanner;

    // Dynamic Parameter Controls
    private static TextField ampField;
    private static TextField freqField;
    private static TextField phaseField;
    private static TextField offsetField;
    private static Slider dutySlider;
    private static Label dutyLabel;

    // Step Controls
    private static TextField stepInitField;
    private static TextField stepFinalField;
    private static TextField stepTimeField;

    // Ramp Controls
    private static TextField rampStartField;
    private static TextField rampEndField;
    private static TextField rampDurField;

    // Pulse Controls
    private static TextField pulseStartField;
    private static TextField pulseWidthField;

    // Exponential Controls
    private static TextField decayRateField;

    // Chirp Controls
    private static TextField chirpStartField;
    private static TextField chirpEndField;

    // Random Controls
    private static TextField randMinField;
    private static TextField randMaxField;

    // Top-Level Wave Option Controls (like Signal Type & Noise Option)
    private static ComboBox<WaveOption> waveOptionCombo;
    private static HBox waveParamsContainer;
    private static TextField waveFreqField;
    private static TextField waveAmpField;
    private static Slider waveAmpSlider;

    // Top-Level Noise Option Controls (like Signal Type)
    private static ComboBox<NoiseOption> noiseOptionCombo;
    private static HBox noiseLevelContainer;
    private static TextField noiseLevelField;
    private static Slider noiseLevelSlider;

    // Top-Level Custom Option Controls (like Signal Type & Noise Option)
    private static ComboBox<CustomOption> customOptionCombo;
    private static VBox customFormulaContainer;

    // Top-Level CSV / File Option Controls (like Signal Type & Noise Option)
    private static ComboBox<CsvOption> csvOptionCombo;
    private static VBox csvFileContainer;

    // Pure Gaussian Noise Controls (when Signal Type is Gaussian Noise)
    private static TextField noiseMeanField;
    private static TextField noiseStdDevField;

    // Formula Controls
    private static TextField formulaField;
    private static Label formulaStatusLabel;

    // CSV Controls
    private static Label csvPathLabel;
    private static Label csvStatsLabel;

    // A2D Quantization Stage Controls
    private static CheckBox a2dEnableCheck;
    private static ComboBox<String> a2dOutputModeCombo;
    private static AdcDacSliderPane a2dSliderPane;
    private static VBox a2dSectionContainer;
    private static boolean updatingA2dModeCombo = false;

    // Right Visualization & Manager Controls
    private static StackPane previewHost;
    private static LineChart<Number, Number> previewChart;
    private static TableView<SampleRow> sampleTableView;
    private static ToggleButton graphToggleRef;
    private static ToggleButton tableToggleRef;
    private static Label infoCardSamples;
    private static Label infoCardDuration;
    private static Label infoCardSource;
    private static Label infoCardRate;
    private static Label infoCardPeak;
    private static Label infoCardRms;
    private static Label infoCardWave;
    private static Label infoCardNoise;
    private static Label infoCardFormula;
    private static Label infoCardCsv;

    // Generated Signals Table
    private static TableView<Signal> signalsTableView;
    private static final ObservableList<Signal> generatedSignalsList = FXCollections.observableArrayList();
    private static Label footerLabel;

    // Registry Listener
    private static SignalRegistryListener registryListener;

    private UI_Signal_FeedArtificial_Main() {
    }

    /**
     * Opens the Feed Artificial window.
     */
    public static void open(UI_Main ide) {
        open(ide, null);
    }

    /**
     * Opens the Feed Artificial window pre-configured with a preset or signal type.
     */
    public static void open(UI_Main ide, String initialPreset) {
        activeIde = ide;

        if (window != null && window.isShowing()) {
            if (initialPreset != null) {
                applyPreset(initialPreset);
            }
            window.toFront();
            window.requestFocus();
            return;
        }

        window = new Stage();
        window.setTitle(WINDOW_TITLE);
        window.setResizable(true);
        window.setMinWidth(1000);
        window.setMinHeight(680);
        window.initModality(Modality.NONE);

        applyWindowIcon(window);

        if (ide != null && ide.stage != null) {
            window.initOwner(ide.stage);
        }

        BorderPane root = buildRoot();

        if (initialPreset != null) {
            applyPreset(initialPreset);
        }

        Scene scene = new Scene(root, 1080, 720);
        if (ide != null && ide.stage != null && ide.stage.getScene() != null) {
            scene.getStylesheets().addAll(ide.stage.getScene().getStylesheets());
        }

        window.setScene(scene);
        window.setOnHidden(event -> {
            stopLiveFeedTimer();
            if (registryListener != null) {
                SignalRegistry.removeRegistryListener(registryListener);
            }
            window = null;
        });

        // Register registry listener to refresh table when signals are added or removed
        registryListener = new SignalRegistryListener() {
            @Override
            public void onSignalAdded(Domain domain, Source source, Signal signal) {
                if (domain == Domain.SENSOR && source == Source.ARTIFICIAL) {
                    Platform.runLater(UI_Signal_FeedArtificial_Main::refreshSignalsTable);
                }
            }

            @Override
            public void onSignalRemoved(Domain domain, Source source, Signal signal) {
                if (domain == Domain.SENSOR && source == Source.ARTIFICIAL) {
                    Platform.runLater(UI_Signal_FeedArtificial_Main::refreshSignalsTable);
                }
            }
        };
        SignalRegistry.addRegistryListener(registryListener);

        refreshSignalsTable();

        window.show();
        window.centerOnScreen();

        // Perform initial preview
        executePreview();
    }

    public static void applyPreset(String preset) {
        if (preset == null || typeCombo == null) return;
        String lower = preset.toLowerCase(Locale.ROOT);
        if (lower.contains("chirp") || lower.contains("sweep")) {
            typeCombo.setValue(SignalType.CHIRP);
        } else if (lower.contains("sine")) {
            typeCombo.setValue(SignalType.SINE);
        } else if (lower.contains("square") || lower.contains("clock") || lower.contains("electrical")) {
            typeCombo.setValue(SignalType.SQUARE);
        } else if (lower.contains("triangle") || lower.contains("pressure")) {
            if (waveOptionCombo != null) waveOptionCombo.setValue(WaveOption.TRIANGLE);
            typeCombo.setValue(SignalType.CONSTANT);
        } else if (lower.contains("sawtooth")) {
            if (waveOptionCombo != null) waveOptionCombo.setValue(WaveOption.SAWTOOTH);
            typeCombo.setValue(SignalType.CONSTANT);
        } else if (lower.contains("pulse")) {
            typeCombo.setValue(SignalType.PULSE);
        } else if (lower.contains("exponential") || lower.contains("decay") || lower.contains("growth")) {
            typeCombo.setValue(SignalType.EXPONENTIAL);
        } else if (lower.contains("constant") || lower.contains("dc")) {
            typeCombo.setValue(SignalType.CONSTANT);
        } else if (lower.contains("step")) {
            typeCombo.setValue(SignalType.STEP);
        } else if (lower.contains("ramp") || lower.contains("thermal")) {
            typeCombo.setValue(SignalType.RAMP);
        } else if (lower.contains("noisy") || lower.contains("gaussian") || lower.contains("random") || lower.contains("noise")) {
            if (noiseOptionCombo != null) noiseOptionCombo.setValue(NoiseOption.GAUSSIAN);
            typeCombo.setValue(SignalType.STEP);
        } else if (lower.contains("custom") || lower.contains("formula")) {
            if (customOptionCombo != null) customOptionCombo.setValue(CustomOption.REPLACE);
            typeCombo.setValue(SignalType.STEP);
        } else if (lower.contains("csv") || lower.contains("file")) {
            if (csvOptionCombo != null) csvOptionCombo.setValue(CsvOption.REPLACE);
            typeCombo.setValue(SignalType.STEP);
        } else {
            typeCombo.setValue(SignalType.STEP);
        }
    }

    // =========================================================================
    // UI Layout Construction
    // =========================================================================

    private static BorderPane buildRoot() {
        BorderPane root = new BorderPane();

        // Header
        root.setTop(buildHeader());

        // Center SplitPane: Configuration (Left) & Preview + Table (Right)
        SplitPane mainSplit = new SplitPane();
        mainSplit.getItems().addAll(buildConfigPanel(), buildRightPane());
        mainSplit.setDividerPositions(0.38);
        root.setCenter(mainSplit);

        // Footer
        root.setBottom(buildFooter());

        return root;
    }

    private static HBox buildHeader() {
        Label title = new Label(WINDOW_TITLE);
        title.setStyle("-fx-text-fill: white; -fx-font-size: 14.5px; -fx-font-weight: bold;");

        Label subtitle = new Label("Sensors Ribbon • Artificial Waveform Synthesizer & Live Signal Feed");
        subtitle.setStyle("-fx-text-fill: #bcd3e8; -fx-font-size: 11.5px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(12, title, spacer, subtitle);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 8, 16));
        bar.setStyle("-fx-background-color: " + NAVY_BLUE + ";");
        return bar;
    }

    private static VBox buildConfigPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(14));
        panel.getStyleClass().add("signal-compare-controls");

        Label sectionTitle = new Label("FEED ARTIFICIAL CONFIGURATION");
        sectionTitle.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        // 1. Top-Level Option Selectors: Signal Type, Wave Option, Noise Option, Custom Option, CSV/File Option
        Label typeLabel = new Label("Signal Type:");
        typeLabel.getStyleClass().add("signal-compare-controls-label");

        typeCombo = new ComboBox<>();
        typeCombo.getItems().addAll(SignalType.values());
        typeCombo.setValue(SignalType.STEP);
        typeCombo.setMaxWidth(Double.MAX_VALUE);

        Label waveOptionLabel = new Label("Wave Option:");
        waveOptionLabel.getStyleClass().add("signal-compare-controls-label");

        waveOptionCombo = new ComboBox<>();
        waveOptionCombo.getItems().addAll(WaveOption.values());
        waveOptionCombo.setValue(WaveOption.NONE);
        waveOptionCombo.setMaxWidth(Double.MAX_VALUE);
        waveOptionCombo.setTooltip(new Tooltip("Select secondary wave profile to superimpose onto the synthesized waveform"));

        HBox row1 = new HBox(8,
                new VBox(3, typeLabel, typeCombo),
                new VBox(3, waveOptionLabel, waveOptionCombo));
        HBox.setHgrow(row1.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(row1.getChildren().get(1), Priority.ALWAYS);

        Label noiseOptionLabel = new Label("Noise Option:");
        noiseOptionLabel.getStyleClass().add("signal-compare-controls-label");

        noiseOptionCombo = new ComboBox<>();
        noiseOptionCombo.getItems().addAll(NoiseOption.values());
        noiseOptionCombo.setValue(NoiseOption.NONE);
        noiseOptionCombo.setMaxWidth(Double.MAX_VALUE);
        noiseOptionCombo.setTooltip(new Tooltip("Select noise profile to inject onto the synthesized waveform"));

        Label customOptionLabel = new Label("Custom Option:");
        customOptionLabel.getStyleClass().add("signal-compare-controls-label");

        customOptionCombo = new ComboBox<>();
        customOptionCombo.getItems().addAll(CustomOption.values());
        customOptionCombo.setValue(CustomOption.NONE);
        customOptionCombo.setMaxWidth(Double.MAX_VALUE);
        customOptionCombo.setTooltip(new Tooltip("Select custom formula mode (replace base signal or superimpose)"));

        HBox row2 = new HBox(8,
                new VBox(3, noiseOptionLabel, noiseOptionCombo),
                new VBox(3, customOptionLabel, customOptionCombo));
        HBox.setHgrow(row2.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(row2.getChildren().get(1), Priority.ALWAYS);

        Label csvOptionLabel = new Label("CSV / File Replace:");
        csvOptionLabel.getStyleClass().add("signal-compare-controls-label");

        csvOptionCombo = new ComboBox<>();
        csvOptionCombo.getItems().addAll(CsvOption.values());
        csvOptionCombo.setValue(CsvOption.NONE);
        csvOptionCombo.setMaxWidth(Double.MAX_VALUE);
        csvOptionCombo.setTooltip(new Tooltip("Select CSV/file data mode (replace base signal or superimpose)"));

        HBox row3 = new HBox(8, new VBox(3, csvOptionLabel, csvOptionCombo));
        HBox.setHgrow(row3.getChildren().get(0), Priority.ALWAYS);

        // Wave Parameters Row (visible when Wave Option != NONE)
        Label waveFreqLabel = new Label("Wave Freq (Hz):");
        waveFreqLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #cfd6dd; -fx-font-weight: bold;");

        waveFreqField = new TextField("5.0");
        waveFreqField.setPrefWidth(50);

        Label waveAmpLabel = new Label("Amp (V):");
        waveAmpLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #cfd6dd; -fx-font-weight: bold;");

        waveAmpField = new TextField("0.50");
        waveAmpField.setPrefWidth(50);

        waveAmpSlider = new Slider(0.0, 5.0, 0.50);
        HBox.setHgrow(waveAmpSlider, Priority.ALWAYS);

        waveAmpSlider.valueProperty().addListener((obs, o, n) -> {
            if (!waveAmpField.isFocused()) {
                waveAmpField.setText(String.format(Locale.ROOT, "%.2f", n.doubleValue()));
            }
            if (waveOptionCombo.getValue() != WaveOption.NONE) {
                executePreview();
            }
        });

        waveAmpField.textProperty().addListener((obs, o, n) -> {
            try {
                double val = Double.parseDouble(n.trim());
                if (val >= 0) {
                    waveAmpSlider.setValue(Math.min(5.0, val));
                    if (waveOptionCombo.getValue() != WaveOption.NONE) {
                        executePreview();
                    }
                }
            } catch (Exception ignored) {
            }
        });

        waveFreqField.textProperty().addListener((obs, o, n) -> {
            try {
                double val = Double.parseDouble(n.trim());
                if (val > 0 && waveOptionCombo.getValue() != WaveOption.NONE) {
                    executePreview();
                }
            } catch (Exception ignored) {
            }
        });

        waveParamsContainer = new HBox(8, waveFreqLabel, waveFreqField, waveAmpLabel, waveAmpField, waveAmpSlider);
        waveParamsContainer.setAlignment(Pos.CENTER_LEFT);
        waveParamsContainer.setStyle("-fx-background-color: rgba(52,152,219,0.12); -fx-padding: 5 8 5 8; -fx-background-radius: 4; -fx-border-color: rgba(52,152,219,0.35); -fx-border-radius: 4;");
        waveParamsContainer.setVisible(false);
        waveParamsContainer.setManaged(false);

        waveOptionCombo.valueProperty().addListener((obs, o, n) -> {
            boolean hasWave = (n != null && n != WaveOption.NONE);
            waveParamsContainer.setVisible(hasWave);
            waveParamsContainer.setManaged(hasWave);
            if (hasWave) {
                ensureA2dWaveformMode();
            }
            suggestSignalName(typeCombo.getValue());
            executePreview();
        });

        // Noise Level Row (visible when Noise Option != NONE)
        Label noiseLvlLabel = new Label("Noise Level (V):");
        noiseLvlLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #cfd6dd; -fx-font-weight: bold;");

        noiseLevelField = new TextField("0.10");
        noiseLevelField.setPrefWidth(55);

        noiseLevelSlider = new Slider(0.0, 1.0, 0.10);
        HBox.setHgrow(noiseLevelSlider, Priority.ALWAYS);

        noiseLevelSlider.valueProperty().addListener((obs, o, n) -> {
            if (!noiseLevelField.isFocused()) {
                noiseLevelField.setText(String.format(Locale.ROOT, "%.2f", n.doubleValue()));
            }
            if (noiseOptionCombo.getValue() != NoiseOption.NONE) {
                executePreview();
            }
        });

        noiseLevelField.textProperty().addListener((obs, o, n) -> {
            try {
                double val = Double.parseDouble(n.trim());
                if (val >= 0) {
                    noiseLevelSlider.setValue(Math.min(1.0, val));
                    if (noiseOptionCombo.getValue() != NoiseOption.NONE) {
                        executePreview();
                    }
                }
            } catch (Exception ignored) {
            }
        });

        noiseLevelContainer = new HBox(8, noiseLvlLabel, noiseLevelField, noiseLevelSlider);
        noiseLevelContainer.setAlignment(Pos.CENTER_LEFT);
        noiseLevelContainer.setStyle("-fx-background-color: rgba(230,126,34,0.1); -fx-padding: 5 8 5 8; -fx-background-radius: 4; -fx-border-color: rgba(230,126,34,0.35); -fx-border-radius: 4;");
        noiseLevelContainer.setVisible(false);
        noiseLevelContainer.setManaged(false);

        noiseOptionCombo.valueProperty().addListener((obs, o, n) -> {
            boolean hasNoise = (n != null && n != NoiseOption.NONE);
            noiseLevelContainer.setVisible(hasNoise);
            noiseLevelContainer.setManaged(hasNoise);
            suggestSignalName(typeCombo.getValue());
            executePreview();
        });

        // Custom Formula Container (visible when Custom Option != NONE or SignalType == CUSTOM_FORMULA)
        Label formulaTitle = new Label("Custom Formula Expression:");
        formulaTitle.setStyle("-fx-font-size: 11px; -fx-text-fill: #d2b4de; -fx-font-weight: bold;");

        formulaField = new TextField("A * sin(2 * pi * f * t) + offset");
        formulaField.setPromptText("e.g. A * sin(2 * pi * f * t) + 0.5 * cos(4 * pi * f * t)");

        formulaStatusLabel = new Label("✓ Valid formula syntax");
        formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #2ecc71;");

        Label formulaVarsHint = new Label("Vars: t, A, f, phase, offset | Functions: sin, cos, abs, exp, sqrt, ^");
        formulaVarsHint.setStyle("-fx-font-size: 10px; -fx-text-fill: #aeb6bf;");

        customFormulaContainer = new VBox(4, formulaTitle, formulaField, formulaStatusLabel, formulaVarsHint);
        customFormulaContainer.setStyle("-fx-background-color: rgba(142, 68, 173, 0.12); -fx-padding: 7 10 7 10; -fx-background-radius: 4; -fx-border-color: rgba(142, 68, 173, 0.35); -fx-border-radius: 4;");
        customFormulaContainer.setVisible(false);
        customFormulaContainer.setManaged(false);

        formulaField.textProperty().addListener((obs, o, n) -> {
            String err = FormulaParser.validate(n);
            if (err == null) {
                formulaStatusLabel.setText("✓ Valid formula syntax");
                formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #2ecc71;");
                if (customOptionCombo.getValue() != CustomOption.NONE) {
                    executePreview();
                }
            } else {
                formulaStatusLabel.setText("⚠ " + err);
                formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #e74c3c;");
            }
        });

        customOptionCombo.valueProperty().addListener((obs, o, n) -> {
            updateFormulaContainerVisibility();
            suggestSignalName(typeCombo.getValue());
            executePreview();
        });

        // CSV File Container (visible when CsvOption != NONE or SignalType == CSV_REPLAY)
        Button browseCsvBtn = new Button("📁 Browse CSV File...");
        browseCsvBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 5 12 5 12; -fx-background-radius: 3; -fx-cursor: hand;");
        browseCsvBtn.setOnAction(e -> chooseCsvFile());

        csvPathLabel = new Label("No CSV file selected");
        csvPathLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #a2d9ce;");
        csvPathLabel.setWrapText(true);

        csvStatsLabel = new Label("");
        csvStatsLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #9aa5b1; -fx-font-weight: bold;");

        HBox csvTopBar = new HBox(8, browseCsvBtn, csvPathLabel);
        csvTopBar.setAlignment(Pos.CENTER_LEFT);

        csvFileContainer = new VBox(5, csvTopBar, csvStatsLabel);
        csvFileContainer.setStyle("-fx-background-color: rgba(39, 174, 96, 0.12); -fx-padding: 7 10 7 10; -fx-background-radius: 4; -fx-border-color: rgba(39, 174, 96, 0.35); -fx-border-radius: 4;");
        csvFileContainer.setVisible(false);
        csvFileContainer.setManaged(false);

        csvOptionCombo.valueProperty().addListener((obs, o, n) -> {
            updateCsvContainerVisibility();
            suggestSignalName(typeCombo.getValue());
            executePreview();
        });

        // 2. Signal Name & Unit
        Label nameLabel = new Label("Signal Name:");
        nameLabel.getStyleClass().add("signal-compare-controls-label");

        nameField = new TextField("Test_Step");
        nameField.setPromptText("Enter signal name...");

        Label unitLabel = new Label("Unit:");
        unitLabel.getStyleClass().add("signal-compare-controls-label");

        unitField = new TextField("V");
        unitField.setPrefWidth(55);

        HBox nameUnitRow = new HBox(8,
                new VBox(3, nameLabel, nameField),
                new VBox(3, unitLabel, unitField));
        HBox.setHgrow(nameUnitRow.getChildren().get(0), Priority.ALWAYS);

        // 3. Dynamic Parameters Area
        dynamicParamsContainer = new VBox(8);
        dynamicParamsContainer.setStyle("-fx-background-color: rgba(0,0,0,0.06); -fx-padding: 10; -fx-background-radius: 4; -fx-border-color: rgba(255,255,255,0.08); -fx-border-radius: 4;");
        buildDynamicParamControls();

        // 4. Sampling Rate & Duration
        Label rateLabel = new Label("Sampling Rate (Hz):");
        rateLabel.getStyleClass().add("signal-compare-controls-label");

        rateCombo = new ComboBox<>();
        rateCombo.setEditable(true);
        rateCombo.getItems().addAll("50", "100", "200", "500", "1000", "2000", "5000", "8000", "10000");
        rateCombo.setValue("100");
        rateCombo.setMaxWidth(Double.MAX_VALUE);

        Label durLabel = new Label("Duration (s):");
        durLabel.getStyleClass().add("signal-compare-controls-label");

        durationField = new TextField("10.0");
        durationField.setMaxWidth(Double.MAX_VALUE);

        samplesCountLabel = new Label("Calculated Samples: 1,000");
        samplesCountLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #9aa5b1; -fx-font-weight: bold;");

        HBox rateDurRow = new HBox(8,
                new VBox(3, rateLabel, rateCombo),
                new VBox(3, durLabel, durationField));
        HBox.setHgrow(rateDurRow.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(rateDurRow.getChildren().get(1), Priority.ALWAYS);

        // 5. Live Feed Speed Multiplier
        Label speedLabel = new Label("Feed Animation Speed:");
        speedLabel.getStyleClass().add("signal-compare-controls-label");

        speedCombo = new ComboBox<>();
        speedCombo.getItems().addAll("Live Real-Time (1x)", "Fast Motion (2x)", "Super Fast (5x)", "Instant (0s)");
        speedCombo.setValue("Live Real-Time (1x)");
        speedCombo.setMaxWidth(Double.MAX_VALUE);
        speedCombo.setTooltip(new Tooltip("Choose animation speed for live waveform movement during generation"));

        // 6. Action Buttons (Two-row layout to ensure all button names are fully visible)
        Button previewBtn = new Button("Preview");
        previewBtn.setStyle("-fx-background-color: transparent; -fx-border-color: #5cb3f0; -fx-border-radius: 3; -fx-text-fill: #5cb3f0; -fx-font-weight: bold; -fx-padding: 7 14 7 14; -fx-cursor: hand;");
        previewBtn.setTooltip(new Tooltip("Instant static snapshot of the waveform graph"));
        previewBtn.setMinWidth(Region.USE_PREF_SIZE);
        previewBtn.setOnAction(e -> executePreview());

        generateBtnRef = new Button("Generate Signal");
        generateBtnRef.setStyle("-fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 7 18 7 18; -fx-background-radius: 3; -fx-cursor: hand;");
        generateBtnRef.setTooltip(new Tooltip("Generate and feed the artificial signal with live movement across duration"));
        generateBtnRef.setMinWidth(Region.USE_PREF_SIZE);
        generateBtnRef.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(generateBtnRef, Priority.ALWAYS);
        generateBtnRef.setOnAction(e -> executeGenerateSignal());

        Button clearBtn = new Button("Clear");
        clearBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #9aa5b1; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-padding: 7 12 7 12; -fx-cursor: hand;");
        clearBtn.setMinWidth(Region.USE_PREF_SIZE);
        clearBtn.setOnAction(e -> resetParametersToDefaults());

        HBox primaryActionsRow = new HBox(8, previewBtn, generateBtnRef, clearBtn);
        primaryActionsRow.setAlignment(Pos.CENTER_LEFT);

        Button stepBackBtnLeft = new Button("⏮ Step Back");
        stepBackBtnLeft.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-padding: 6 12 6 12; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepBackBtnLeft.setTooltip(new Tooltip("Step backward in time across the waveform"));
        stepBackBtnLeft.setMinWidth(Region.USE_PREF_SIZE);
        stepBackBtnLeft.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stepBackBtnLeft, Priority.ALWAYS);
        stepBackBtnLeft.setOnAction(e -> stepBackward());

        Button stepFwdBtnLeft = new Button("Step Fwd ⏭");
        stepFwdBtnLeft.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-padding: 6 12 6 12; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepFwdBtnLeft.setTooltip(new Tooltip("Step forward in time across the waveform"));
        stepFwdBtnLeft.setMinWidth(Region.USE_PREF_SIZE);
        stepFwdBtnLeft.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stepFwdBtnLeft, Priority.ALWAYS);
        stepFwdBtnLeft.setOnAction(e -> stepForward());

        HBox steppingRow = new HBox(8, stepBackBtnLeft, stepFwdBtnLeft);
        steppingRow.setAlignment(Pos.CENTER_LEFT);

        VBox actionsContainer = new VBox(6, primaryActionsRow, steppingRow);

        // 7. Status / Validation Banner
        statusBanner = new Label();
        statusBanner.setWrapText(true);
        statusBanner.setMaxWidth(Double.MAX_VALUE);
        statusBanner.setVisible(false);
        statusBanner.setManaged(false);

        // Listeners for changes
        typeCombo.valueProperty().addListener((obs, o, n) -> {
            if (n != null) {
                ensureA2dWaveformMode();
                updateDynamicParamsView(n);
                suggestSignalName(n);
                executePreview();
            }
        });

        rateCombo.getEditor().textProperty().addListener((obs, o, n) -> updateCalculatedSamples());
        rateCombo.valueProperty().addListener((obs, o, n) -> updateCalculatedSamples());
        durationField.textProperty().addListener((obs, o, n) -> updateCalculatedSamples());

        // A2D (Analog-to-Digital Converter) Quantization Section
        a2dEnableCheck = new CheckBox("Enable A2D Quantization (ADC)");
        a2dEnableCheck.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        a2dOutputModeCombo = new ComboBox<>();
        a2dOutputModeCombo.getItems().addAll(
                "Quantize Waveform → Voltage (float32 V)",
                "Quantize Waveform → Digital Codes (uint32)",
                "Slider Value → Voltage (float32 V)",
                "Slider Value → Digital Code (uint32)"
        );
        a2dOutputModeCombo.setValue("Quantize Waveform → Voltage (float32 V)");
        a2dOutputModeCombo.setMaxWidth(Double.MAX_VALUE);

        a2dSliderPane = new AdcDacSliderPane("A2D CONVERTER (VOLTAGE ↔ DIGITAL)");

        Label a2dHintLabel = new Label("Tip: Picking a Signal Type quantizes that waveform (try 2–4 Bits for steps); dragging Digital/Voltage sliders switches to Slider Value mode (DC level).");
        a2dHintLabel.setWrapText(true);
        a2dHintLabel.setStyle("-fx-font-size: 10px; -fx-opacity: 0.78;");

        a2dSectionContainer = new VBox(6, a2dOutputModeCombo, a2dSliderPane, a2dHintLabel);
        a2dSectionContainer.setVisible(false);
        a2dSectionContainer.setManaged(false);

        a2dEnableCheck.selectedProperty().addListener((obs, ov, enabled) -> {
            a2dSectionContainer.setVisible(enabled);
            a2dSectionContainer.setManaged(enabled);
            if (!enabled) {
                unitField.setText("V");
            } else {
                boolean digital = a2dOutputModeCombo.getValue() != null && a2dOutputModeCombo.getValue().contains("uint32");
                unitField.setText(digital ? "counts" : "V");
            }
            executePreview();
        });

        a2dOutputModeCombo.setOnAction(e -> {
            if (!updatingA2dModeCombo && a2dEnableCheck.isSelected()) {
                boolean digital = a2dOutputModeCombo.getValue() != null && a2dOutputModeCombo.getValue().contains("uint32");
                unitField.setText(digital ? "counts" : "V");
                executePreview();
            }
        });

        a2dSliderPane.setOnValueChanged((bits, vMin, vMax, voltage, code) -> {
            if (!a2dEnableCheck.isSelected()) {
                return;
            }
            boolean bitsOrRangeChanged = activeParams.getA2dBitDepth() != bits
                    || Math.abs(activeParams.getA2dVMin() - vMin) > 1e-5f
                    || Math.abs(activeParams.getA2dVMax() - vMax) > 1e-5f;

            String currentMode = a2dOutputModeCombo.getValue();
            boolean isSliderMode = currentMode != null && currentMode.contains("Slider Value");

            if (!bitsOrRangeChanged && !isSliderMode) {
                boolean digital = currentMode != null && currentMode.contains("uint32");
                String targetMode = digital
                        ? "Slider Value → Digital Code (uint32)"
                        : "Slider Value → Voltage (float32 V)";
                updatingA2dModeCombo = true;
                try {
                    a2dOutputModeCombo.setValue(targetMode);
                } finally {
                    updatingA2dModeCombo = false;
                }
                unitField.setText(digital ? "counts" : "V");
                executePreview();
                return;
            }

            if (isSliderMode || bitsOrRangeChanged) {
                executePreview();
            }
        });

        VBox a2dWrapper = new VBox(6, a2dEnableCheck, a2dSectionContainer);
        a2dWrapper.setStyle("-fx-background-color: rgba(0,0,0,0.06); -fx-padding: 8; -fx-background-radius: 4; -fx-border-color: rgba(92,179,240,0.25); -fx-border-radius: 4;");

        panel.getChildren().addAll(
                sectionTitle,
                row1,
                row2,
                row3,
                waveParamsContainer,
                noiseLevelContainer,
                customFormulaContainer,
                csvFileContainer,
                nameUnitRow,
                dynamicParamsContainer,
                a2dWrapper,
                rateDurRow,
                samplesCountLabel,
                new VBox(3, speedLabel, speedCombo),
                new Separator(),
                actionsContainer,
                statusBanner
        );

        ScrollPane scroll = new ScrollPane(panel);
        scroll.setFitToWidth(true);
        scroll.setMinWidth(360);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox container = new VBox(scroll);
        container.setMinWidth(360);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return container;
    }

    private static void buildDynamicParamControls() {
        ampField = new TextField("1.0");
        freqField = new TextField("1.0");
        phaseField = new TextField("0.0");
        offsetField = new TextField("0.0");
        dutySlider = new Slider(5, 95, 50);
        dutyLabel = new Label("50%");
        dutySlider.valueProperty().addListener((obs, o, n) ->
                dutyLabel.setText(String.format(Locale.ROOT, "%.0f%%", n.doubleValue())));

        stepInitField = new TextField("0.0");
        stepFinalField = new TextField("1.0");
        stepTimeField = new TextField("1.0");

        rampStartField = new TextField("0.0");
        rampEndField = new TextField("1.0");
        rampDurField = new TextField("5.0");

        pulseStartField = new TextField("1.0");
        pulseWidthField = new TextField("2.0");

        decayRateField = new TextField("1.0");

        chirpStartField = new TextField("1.0");
        chirpEndField = new TextField("12.0");

        randMinField = new TextField("-1.0");
        randMaxField = new TextField("1.0");

        noiseMeanField = new TextField("0.0");
        noiseStdDevField = new TextField("1.0");

        formulaField = new TextField("A * sin(2 * pi * f * t) + offset");
        formulaStatusLabel = new Label("✓ Syntax OK");
        formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #2ecc71;");
        formulaField.textProperty().addListener((obs, o, n) -> {
            String err = FormulaParser.validate(n);
            if (err == null) {
                formulaStatusLabel.setText("✓ Syntax OK");
                formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #2ecc71;");
            } else {
                formulaStatusLabel.setText("⚠ " + err);
                formulaStatusLabel.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #e74c3c;");
            }
        });

        csvPathLabel = new Label("No CSV file selected");
        csvPathLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #9aa5b1;");
        csvStatsLabel = new Label();
        csvStatsLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #5cb3f0;");

        updateDynamicParamsView(SignalType.STEP);
    }

    private static void updateDynamicParamsView(SignalType type) {
        dynamicParamsContainer.getChildren().clear();

        Label header = new Label(type.getDisplayName() + " Parameters");
        header.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #cfd6dd;");
        dynamicParamsContainer.getChildren().add(header);

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);

        switch (type) {
            case CONSTANT -> {
                grid.add(new Label("Constant Level (DC):"), 0, 0);
                grid.add(offsetField, 1, 0);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case STEP -> {
                grid.add(new Label("Initial Value:"), 0, 0);
                grid.add(stepInitField, 1, 0);
                grid.add(new Label("Final Value:"), 0, 1);
                grid.add(stepFinalField, 1, 1);
                grid.add(new Label("Step Time (s):"), 0, 2);
                grid.add(stepTimeField, 1, 2);
                grid.add(new Label("Offset (DC):"), 0, 3);
                grid.add(offsetField, 1, 3);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case RAMP -> {
                grid.add(new Label("Start Value:"), 0, 0);
                grid.add(rampStartField, 1, 0);
                grid.add(new Label("End Value:"), 0, 1);
                grid.add(rampEndField, 1, 1);
                grid.add(new Label("Ramp Duration (s):"), 0, 2);
                grid.add(rampDurField, 1, 2);
                grid.add(new Label("Offset (DC):"), 0, 3);
                grid.add(offsetField, 1, 3);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case PULSE -> {
                grid.add(new Label("Pulse Amplitude:"), 0, 0);
                grid.add(ampField, 1, 0);
                grid.add(new Label("Pulse Start (s):"), 0, 1);
                grid.add(pulseStartField, 1, 1);
                grid.add(new Label("Pulse Width (s):"), 0, 2);
                grid.add(pulseWidthField, 1, 2);
                grid.add(new Label("Offset (DC):"), 0, 3);
                grid.add(offsetField, 1, 3);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case EXPONENTIAL -> {
                grid.add(new Label("Amplitude (A):"), 0, 0);
                grid.add(ampField, 1, 0);
                grid.add(new Label("Decay Rate (k):"), 0, 1);
                grid.add(decayRateField, 1, 1);
                grid.add(new Label("Offset (DC):"), 0, 2);
                grid.add(offsetField, 1, 2);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case SINE -> {
                grid.add(new Label("Amplitude:"), 0, 0);
                grid.add(ampField, 1, 0);
                grid.add(new Label("Frequency (Hz):"), 0, 1);
                grid.add(freqField, 1, 1);
                grid.add(new Label("Phase (deg):"), 0, 2);
                grid.add(phaseField, 1, 2);
                grid.add(new Label("Offset (DC):"), 0, 3);
                grid.add(offsetField, 1, 3);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case SQUARE -> {
                grid.add(new Label("Amplitude:"), 0, 0);
                grid.add(ampField, 1, 0);
                grid.add(new Label("Frequency (Hz):"), 0, 1);
                grid.add(freqField, 1, 1);
                HBox dutyBox = new HBox(6, dutySlider, dutyLabel);
                dutyBox.setAlignment(Pos.CENTER_LEFT);
                grid.add(new Label("Duty Cycle:"), 0, 2);
                grid.add(dutyBox, 1, 2);
                grid.add(new Label("Phase (deg):"), 0, 3);
                grid.add(phaseField, 1, 3);
                grid.add(new Label("Offset (DC):"), 0, 4);
                grid.add(offsetField, 1, 4);
                dynamicParamsContainer.getChildren().add(grid);
            }
            case CHIRP -> {
                grid.add(new Label("Amplitude:"), 0, 0);
                grid.add(ampField, 1, 0);
                grid.add(new Label("Start Freq (Hz):"), 0, 1);
                grid.add(chirpStartField, 1, 1);
                grid.add(new Label("End Freq (Hz):"), 0, 2);
                grid.add(chirpEndField, 1, 2);
                grid.add(new Label("Phase (deg):"), 0, 3);
                grid.add(phaseField, 1, 3);
                grid.add(new Label("Offset (DC):"), 0, 4);
                grid.add(offsetField, 1, 4);
                dynamicParamsContainer.getChildren().add(grid);
            }
        }

        updateFormulaContainerVisibility();
        updateCsvContainerVisibility();
    }

    private static void updateFormulaContainerVisibility() {
        if (customFormulaContainer != null) {
            boolean show = (customOptionCombo != null && customOptionCombo.getValue() != CustomOption.NONE);
            customFormulaContainer.setVisible(show);
            customFormulaContainer.setManaged(show);
        }
    }

    private static void updateCsvContainerVisibility() {
        if (csvFileContainer != null) {
            boolean show = (csvOptionCombo != null && csvOptionCombo.getValue() != CsvOption.NONE);
            csvFileContainer.setVisible(show);
            csvFileContainer.setManaged(show);
        }
    }

    private static void chooseCsvFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Signal CSV File");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"),
                new FileChooser.ExtensionFilter("Text Files (*.txt)", "*.txt"),
                new FileChooser.ExtensionFilter("All Files (*.*)", "*.*")
        );
        File file = chooser.showOpenDialog(window);
        if (file != null) {
            activeParams.setCsvFile(file);
            csvPathLabel.setText(file.getName());
            csvPathLabel.setTooltip(new Tooltip(file.getAbsolutePath()));

            try {
                double fallback = Double.parseDouble(getRateString());
                SignalCsvUtil.CsvSignalData testRead = SignalCsvUtil.readFromCsv(file, fallback);
                csvStatsLabel.setText(String.format(Locale.ROOT,
                        "Loaded: %,d samples | Rate: %.1f Hz | Dur: %.2f s",
                        testRead.sampleCount(), testRead.sampleRate(), testRead.duration()));
                rateCombo.setValue(String.format(Locale.ROOT, "%.0f", testRead.sampleRate()));
                durationField.setText(String.format(Locale.ROOT, "%.2f", testRead.duration()));
                nameField.setText("Replay_" + file.getName().replaceFirst("\\.[^.]+$", ""));
                updateCalculatedSamples();
                executePreview();
            } catch (Exception ex) {
                csvStatsLabel.setText("Error reading CSV: " + ex.getMessage());
                csvStatsLabel.setStyle("-fx-text-fill: #e74c3c;");
            }
        }
    }

    private static SplitPane buildRightPane() {
        SplitPane split = new SplitPane();
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);

        // Top Section: Signal Preview (Graph / Table) + Information Card
        VBox previewSection = buildPreviewSection();

        // Bottom Section: Generated Signals Manager Table
        VBox managerSection = buildManagerSection();

        split.getItems().addAll(previewSection, managerSection);
        split.setDividerPositions(0.58);
        return split;
    }

    private static VBox buildPreviewSection() {
        VBox section = new VBox(6);
        section.setPadding(new Insets(8, 12, 6, 12));

        // Preview Header Row with View Toggles
        Label title = new Label("SIGNAL PREVIEW");
        title.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #5cb3f0;");

        graphToggleRef = new ToggleButton("Waveform Graph");
        graphToggleRef.setSelected(true);
        graphToggleRef.setStyle("-fx-font-size: 11px;");

        tableToggleRef = new ToggleButton("Sample Data Table");
        tableToggleRef.setStyle("-fx-font-size: 11px;");

        ToggleGroup viewGroup = new ToggleGroup();
        graphToggleRef.setToggleGroup(viewGroup);
        tableToggleRef.setToggleGroup(viewGroup);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox headerRow = new HBox(8, title, spacer, graphToggleRef, tableToggleRef);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // Preview Host (Holds Chart or Table)
        previewHost = new StackPane();
        VBox.setVgrow(previewHost, Priority.ALWAYS);

        // Chart View
        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Time (s)");
        xAxis.setForceZeroInRange(false);

        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Value (V)");
        yAxis.setForceZeroInRange(false);

        previewChart = new LineChart<>(xAxis, yAxis);
        previewChart.setCreateSymbols(false);
        previewChart.setAnimated(false);
        previewChart.setLegendVisible(true);
        previewChart.getStyleClass().add("signal-compare-chart");

        // Table View
        sampleTableView = new TableView<>();
        sampleTableView.setPlaceholder(new Label("No sample data available."));

        TableColumn<SampleRow, Integer> idxCol = new TableColumn<>("#");
        idxCol.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().index()));
        idxCol.setPrefWidth(50);

        TableColumn<SampleRow, String> timeCol = new TableColumn<>("Time (s)");
        timeCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().timeStr()));
        timeCol.setPrefWidth(120);

        TableColumn<SampleRow, String> valCol = new TableColumn<>("Value");
        valCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().valueStr()));
        valCol.setPrefWidth(140);

        sampleTableView.getColumns().addAll(idxCol, timeCol, valCol);
        sampleTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        previewHost.getChildren().setAll(previewChart);

        viewGroup.selectedToggleProperty().addListener((obs, o, n) -> {
            if (n == tableToggleRef) {
                previewHost.getChildren().setAll(sampleTableView);
            } else {
                graphToggleRef.setSelected(true);
                previewHost.getChildren().setAll(previewChart);
            }
        });

        // Live Feed Transport & Stepping Controls Bar
        HBox playbackBar = buildPlaybackBar();

        // SIGNAL INFORMATION Card
        HBox infoCard = buildInfoCard();

        section.getChildren().addAll(headerRow, previewHost, playbackBar, infoCard);
        return section;
    }

    private static HBox buildPlaybackBar() {
        stepBackBtn = new Button("⏮ Step Back");
        stepBackBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepBackBtn.setTooltip(new Tooltip("Step backward in time across waveform"));
        stepBackBtn.setOnAction(e -> stepBackward());

        playPauseBtn = new Button("⏸ Pause");
        playPauseBtn.setStyle("-fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        playPauseBtn.setTooltip(new Tooltip("Pause or resume waveform playback"));
        playPauseBtn.setOnAction(e -> togglePlayPause());

        stepFwdBtn = new Button("Step Fwd ⏭");
        stepFwdBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        stepFwdBtn.setTooltip(new Tooltip("Step forward in time across waveform"));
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

        liveFeedStatusLabel = new Label("● Ready");
        liveFeedStatusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #2ecc71;");
        liveFeedStatusLabel.setMinWidth(Region.USE_PREF_SIZE);

        feedProgressBar = new ProgressBar(0.0);
        feedProgressBar.setVisible(false);
        feedProgressBar.setManaged(false);

        HBox bar = new HBox(6, stepBackBtn, playPauseBtn, stepFwdBtn, stepLabel, stepSizeCombo, playbackSlider, liveFeedStatusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(3, 0, 3, 0));
        return bar;
    }

    private static HBox buildInfoCard() {
        infoCardSamples = new Label("Samples: --");
        infoCardDuration = new Label("Duration: --");
        infoCardSource = new Label("Source: ARTIFICIAL");
        infoCardRate = new Label("Rate: --");
        infoCardPeak = new Label("Peak: --");
        infoCardRms = new Label("RMS: --");
        infoCardWave = new Label("Wave: Base Only");
        infoCardNoise = new Label("Noise: None");
        infoCardFormula = new Label("Formula: None");
        infoCardCsv = new Label("CSV: None");

        String chipStyle = "-fx-background-color: rgba(0,0,0,0.2); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #dfe4e9;";
        infoCardSamples.setStyle(chipStyle);
        infoCardDuration.setStyle(chipStyle);
        infoCardSource.setStyle(chipStyle + " -fx-text-fill: #5cb3f0; -fx-font-weight: bold;");
        infoCardRate.setStyle(chipStyle);
        infoCardPeak.setStyle(chipStyle);
        infoCardRms.setStyle(chipStyle);
        infoCardWave.setStyle(chipStyle);
        infoCardNoise.setStyle(chipStyle);
        infoCardFormula.setStyle(chipStyle);
        infoCardCsv.setStyle(chipStyle);

        HBox card = new HBox(6, infoCardSource, infoCardSamples, infoCardDuration, infoCardRate, infoCardPeak, infoCardRms, infoCardWave, infoCardNoise, infoCardFormula, infoCardCsv);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(3, 2, 3, 2));
        return card;
    }

    private static VBox buildManagerSection() {
        VBox section = new VBox(6);
        section.setPadding(new Insets(6, 12, 8, 12));

        Label title = new Label("GENERATED SIGNALS (Sensors / Artificial Registry)");
        title.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #cfd6dd;");

        signalsTableView = new TableView<>();
        signalsTableView.setItems(generatedSignalsList);
        signalsTableView.setPlaceholder(new Label("No artificial signals generated yet. Click 'Generate Signal' above."));
        VBox.setVgrow(signalsTableView, Priority.ALWAYS);

        TableColumn<Signal, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().id()));
        idCol.setPrefWidth(75);

        TableColumn<Signal, String> nameCol = new TableColumn<>("Signal Name");
        nameCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().name()));
        nameCol.setPrefWidth(140);

        TableColumn<Signal, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().signalType()));
        typeCol.setPrefWidth(110);

        TableColumn<Signal, String> srcCol = new TableColumn<>("Source");
        srcCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().sourceType()));
        srcCol.setPrefWidth(85);

        TableColumn<Signal, Integer> samplesCol = new TableColumn<>("Samples");
        samplesCol.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().length()));
        samplesCol.setPrefWidth(80);

        TableColumn<Signal, String> rateCol = new TableColumn<>("Rate (Hz)");
        rateCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%.0f", d.getValue().sampleRate())));
        rateCol.setPrefWidth(75);

        TableColumn<Signal, String> durCol = new TableColumn<>("Dur (s)");
        durCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(String.format(Locale.ROOT, "%.2f", d.getValue().duration())));
        durCol.setPrefWidth(65);

        TableColumn<Signal, String> timeCol = new TableColumn<>("Created");
        timeCol.setCellValueFactory(d -> new ReadOnlyStringWrapper(d.getValue().creationTime()));
        timeCol.setPrefWidth(130);

        signalsTableView.getColumns().addAll(idCol, nameCol, typeCol, srcCol, samplesCol, rateCol, durCol, timeCol);
        signalsTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        signalsTableView.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    deleteSignalWithConfirmation(sel);
                    event.consume();
                }
            }
        });

        ContextMenu contextMenu = new ContextMenu();
        MenuItem previewItem = new MenuItem("Preview Signal");
        previewItem.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                previewSignal(sel);
            }
        });
        MenuItem regenItem = new MenuItem("Regenerate Signal");
        regenItem.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                loadSignalIntoForm(sel);
            }
        });
        MenuItem deleteItem = new MenuItem("Delete Signal");
        deleteItem.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold;");
        deleteItem.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                deleteSignalWithConfirmation(sel);
            }
        });
        contextMenu.getItems().addAll(previewItem, regenItem, new SeparatorMenuItem(), deleteItem);
        signalsTableView.setContextMenu(contextMenu);

        // Actions toolbar
        Button prevSignalBtn = new Button("◀ Prev");
        prevSignalBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-padding: 5 10 5 10;");
        prevSignalBtn.setTooltip(new Tooltip("Step to previous generated signal"));
        prevSignalBtn.setMinWidth(Region.USE_PREF_SIZE);
        prevSignalBtn.setOnAction(e -> selectPrevSignal());

        Button nextSignalBtn = new Button("Next ▶");
        nextSignalBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-padding: 5 10 5 10;");
        nextSignalBtn.setTooltip(new Tooltip("Step to next generated signal"));
        nextSignalBtn.setMinWidth(Region.USE_PREF_SIZE);
        nextSignalBtn.setOnAction(e -> selectNextSignal());

        Button previewSelectedBtn = new Button("Preview");
        previewSelectedBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #5cb3f0; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-padding: 5 10 5 10;");
        previewSelectedBtn.setTooltip(new Tooltip("Preview selected signal in graph"));
        previewSelectedBtn.setMinWidth(Region.USE_PREF_SIZE);
        previewSelectedBtn.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                previewSignal(sel);
            }
        });

        Button regenBtn = new Button("Regenerate");
        regenBtn.setStyle("-fx-background-color: #2f353d; -fx-text-fill: #dfe4e9; -fx-border-color: #4a535d; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-padding: 5 10 5 10;");
        regenBtn.setTooltip(new Tooltip("Load parameters into form for regeneration"));
        regenBtn.setMinWidth(Region.USE_PREF_SIZE);
        regenBtn.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                loadSignalIntoForm(sel);
            }
        });

        Button deleteSelectedBtn = new Button("Delete");
        deleteSelectedBtn.setStyle("-fx-background-color: rgba(231, 76, 60, 0.2); -fx-text-fill: #e74c3c; -fx-border-color: #e74c3c; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-padding: 5 10 5 10;");
        deleteSelectedBtn.setTooltip(new Tooltip("Delete selected signal from project"));
        deleteSelectedBtn.setMinWidth(Region.USE_PREF_SIZE);
        deleteSelectedBtn.setOnAction(e -> {
            Signal sel = signalsTableView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                deleteSignalWithConfirmation(sel);
            }
        });

        Button compareBtn = new Button("Compare ➔");
        compareBtn.setStyle("-fx-background-color: transparent; -fx-border-color: #1f6fb2; -fx-border-radius: 3; -fx-text-fill: #5cb3f0; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 5 12 5 12;");
        compareBtn.setTooltip(new Tooltip("Open selected signal in Sensors Compare"));
        compareBtn.setMinWidth(Region.USE_PREF_SIZE);
        compareBtn.setOnAction(e -> openCompareWindow());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(6, prevSignalBtn, nextSignalBtn, previewSelectedBtn, regenBtn, deleteSelectedBtn, spacer, compareBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 2, 2, 2));

        section.getChildren().addAll(title, signalsTableView, bar);
        return section;
    }

    private static HBox buildFooter() {
        footerLabel = new Label("Ready to synthesize artificial signals.");
        footerLabel.setStyle("-fx-text-fill: #33383d; -fx-font-size: 11px;");

        HBox footer = new HBox(footerLabel);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(0, 16, 0, 16));
        footer.setMinHeight(27);
        footer.setPrefHeight(27);
        footer.setStyle("-fx-background-color: " + FOOTER_GREY + "; -fx-border-color: " + FOOTER_RULE + " transparent transparent transparent; -fx-border-width: 1 0 0 0;");
        return footer;
    }

    // =========================================================================
    // Parameter Extraction & Generation
    // =========================================================================

    private static String getRateString() {
        if (rateCombo == null) return "100";
        String ed = rateCombo.getEditor() != null ? rateCombo.getEditor().getText() : null;
        if (ed != null && !ed.isBlank()) return ed.trim();
        String val = rateCombo.getValue();
        return (val != null && !val.isBlank()) ? val.trim() : "100";
    }

    private static void updateCalculatedSamples() {
        try {
            double rate = Double.parseDouble(getRateString());
            double dur = Double.parseDouble(durationField.getText().trim());
            int count = (int) Math.round(rate * dur);
            samplesCountLabel.setText(String.format(Locale.ROOT, "Calculated Samples: %,d", count));
        } catch (Exception ignored) {
            samplesCountLabel.setText("Calculated Samples: --");
        }
    }

    private static void suggestSignalName(SignalType type) {
        boolean noisy = (noiseOptionCombo != null && noiseOptionCombo.getValue() != null && noiseOptionCombo.getValue() != NoiseOption.NONE);
        boolean waved = (waveOptionCombo != null && waveOptionCombo.getValue() != null && waveOptionCombo.getValue() != WaveOption.NONE);
        boolean custom = (customOptionCombo != null && customOptionCombo.getValue() != null && customOptionCombo.getValue() != CustomOption.NONE);
        boolean csv = (csvOptionCombo != null && csvOptionCombo.getValue() != null && csvOptionCombo.getValue() != CsvOption.NONE);

        if (csv) {
            nameField.setText("CSV_Replay");
            return;
        }
        if (custom) {
            nameField.setText("Custom_Formula");
            return;
        }
        String prefix = (waved && noisy) ? "ModNoisy_" : waved ? "Mod_" : noisy ? "Noisy_" : "Test_";
        String base = switch (type) {
            case CONSTANT -> waved ? "Mod_DC" : "Constant_DC";
            case STEP -> waved ? "Ringing_Step" : prefix + "Step";
            case RAMP -> prefix + "Ramp";
            case PULSE -> prefix + "Pulse";
            case EXPONENTIAL -> prefix + "Exponential";
            case SINE -> prefix + "Sine";
            case SQUARE -> prefix + "Square";
            case CHIRP -> prefix + "Chirp";
        };
        nameField.setText(base);
    }

    private static void readFormIntoParameters(SignalParameters params) throws Exception {
        params.setSignalType(typeCombo.getValue());
        params.setSignalName(nameField.getText() != null ? nameField.getText().trim() : "unnamed");
        params.setUnit(unitField.getText() != null ? unitField.getText().trim() : "V");

        try {
            double rate = Double.parseDouble(getRateString());
            params.setSampleRate(rate);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid sampling rate format: '" + getRateString() + "'");
        }

        try {
            params.setDuration(Double.parseDouble(durationField.getText().trim()));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid duration format: '" + durationField.getText() + "'");
        }

        // Top-Level Wave Option (like Signal Type & Noise Option)
        if (waveOptionCombo != null) {
            WaveOption wOpt = waveOptionCombo.getValue();
            params.setWaveOption(wOpt);
            if (wOpt != null && wOpt != WaveOption.NONE) {
                try {
                    params.setWaveFrequency(Double.parseDouble(waveFreqField.getText().trim()));
                } catch (Exception ex) {
                    params.setWaveFrequency(5.0);
                }
                try {
                    params.setWaveAmplitude(Double.parseDouble(waveAmpField.getText().trim()));
                } catch (Exception ex) {
                    params.setWaveAmplitude(waveAmpSlider != null ? waveAmpSlider.getValue() : 0.50);
                }
            } else {
                params.setWaveAmplitude(0.0);
            }
        }

        // Top-Level Noise Option (like Signal Type)
        if (noiseOptionCombo != null) {
            NoiseOption opt = noiseOptionCombo.getValue();
            params.setNoiseOption(opt);
            if (opt != null && opt != NoiseOption.NONE) {
                try {
                    params.setNoiseLevel(Double.parseDouble(noiseLevelField.getText().trim()));
                } catch (Exception ex) {
                    params.setNoiseLevel(noiseLevelSlider != null ? noiseLevelSlider.getValue() : 0.10);
                }
            } else {
                params.setNoiseLevel(0.0);
            }
        }

        // Top-Level Custom Option (Formula replace or superimpose)
        if (customOptionCombo != null) {
            CustomOption cOpt = customOptionCombo.getValue();
            params.setCustomOption(cOpt);
            if (cOpt != null && cOpt != CustomOption.NONE) {
                params.setFormula(formulaField.getText() != null ? formulaField.getText().trim() : "");
            }
        }

        // Top-Level CSV / File Option (CSV replace or superimpose)
        if (csvOptionCombo != null) {
            CsvOption csvOpt = csvOptionCombo.getValue();
            params.setCsvOption(csvOpt);
            if (csvOpt != null && csvOpt != CsvOption.NONE) {
                if (activeParams.getCsvFile() == null) {
                    throw new IllegalArgumentException("No CSV file selected. Please click '📁 Browse CSV File...'.");
                }
                params.setCsvFile(activeParams.getCsvFile());
            }
        }

        if (activeParams.getCsvFile() != null) {
            params.setCsvFile(activeParams.getCsvFile());
        }

        // A2D Stage Configuration
        if (a2dEnableCheck != null && a2dSliderPane != null) {
            boolean enabled = a2dEnableCheck.isSelected();
            params.setA2dEnabled(enabled);
            params.setA2dBitDepth(a2dSliderPane.getBitDepth());
            params.setA2dVMin(a2dSliderPane.getVMin());
            params.setA2dVMax(a2dSliderPane.getVMax());
            String mode = a2dOutputModeCombo != null ? a2dOutputModeCombo.getValue() : null;
            boolean digital = mode != null && mode.contains("uint32");
            boolean useSlider = mode != null && mode.contains("Slider Value");
            params.setA2dOutputDigitalCodes(digital);
            params.setA2dUseSliderValue(useSlider);
            params.setA2dSliderVoltage(a2dSliderPane.getVoltage());
        }

        // Type specific fields
        switch (params.getSignalType()) {
            case CONSTANT -> params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            case STEP -> {
                params.setStepInitial(Double.parseDouble(stepInitField.getText().trim()));
                params.setStepFinal(Double.parseDouble(stepFinalField.getText().trim()));
                params.setStepTime(Double.parseDouble(stepTimeField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
            case RAMP -> {
                params.setRampStart(Double.parseDouble(rampStartField.getText().trim()));
                params.setRampEnd(Double.parseDouble(rampEndField.getText().trim()));
                params.setRampDuration(Double.parseDouble(rampDurField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
            case PULSE -> {
                params.setAmplitude(Double.parseDouble(ampField.getText().trim()));
                params.setPulseStart(Double.parseDouble(pulseStartField.getText().trim()));
                params.setPulseWidth(Double.parseDouble(pulseWidthField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
            case EXPONENTIAL -> {
                params.setAmplitude(Double.parseDouble(ampField.getText().trim()));
                params.setDecayRate(Double.parseDouble(decayRateField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
            case SINE -> {
                params.setAmplitude(Double.parseDouble(ampField.getText().trim()));
                params.setFrequency(Double.parseDouble(freqField.getText().trim()));
                params.setPhase(Double.parseDouble(phaseField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
            case SQUARE -> {
                params.setAmplitude(Double.parseDouble(ampField.getText().trim()));
                params.setFrequency(Double.parseDouble(freqField.getText().trim()));
                params.setPhase(Double.parseDouble(phaseField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
                params.setDutyCycle(dutySlider.getValue() / 100.0);
            }
            case CHIRP -> {
                params.setAmplitude(Double.parseDouble(ampField.getText().trim()));
                params.setChirpStartFreq(Double.parseDouble(chirpStartField.getText().trim()));
                params.setChirpEndFreq(Double.parseDouble(chirpEndField.getText().trim()));
                params.setPhase(Double.parseDouble(phaseField.getText().trim()));
                params.setOffset(Double.parseDouble(offsetField.getText().trim()));
            }
        }
    }

    private static void executePreview() {
        try {
            stopLiveFeedTimer();
            if (graphToggleRef != null) {
                graphToggleRef.setSelected(true);
            }
            if (previewHost != null && previewChart != null) {
                previewHost.getChildren().setAll(previewChart);
            }
            readFormIntoParameters(activeParams);

            GeneratedSignalResult result = ArtificialSignalGenerator.generate(activeParams);
            lastResult = result;

            updateChartView(result.samples(), activeParams.getSampleRate(), activeParams.getSignalName(), activeParams.getSignalType());
            updateSampleTableView(result.samples(), activeParams.getSampleRate());
            updateMetricsView(result);

            currentPlaybackTime = activeParams.getDuration();
            if (playbackSlider != null) {
                playbackSlider.setMax(activeParams.getDuration());
                playbackSlider.setValue(activeParams.getDuration());
            }
            if (liveFeedStatusLabel != null) {
                liveFeedStatusLabel.setText(String.format(Locale.ROOT, "● Preview: %.2f s", activeParams.getDuration()));
            }

            showStatusSuccess("✓ Preview updated for '" + activeParams.getSignalName() + "' (" + result.samples().length + " samples).");

        } catch (Exception ex) {
            showStatusError(ex.getMessage());
        }
    }

    /**
     * Executes signal generation with live waveform animation movement across the configured duration time.
     */
    private static void executeGenerateSignal() {
        if (isLiveFeeding) {
            // User clicked Stop / Complete while feeding
            completeLiveFeedEarly();
            return;
        }

        try {
            if (graphToggleRef != null) {
                graphToggleRef.setSelected(true);
            }
            if (previewHost != null && previewChart != null) {
                previewHost.getChildren().setAll(previewChart);
            }
            readFormIntoParameters(activeParams);

            GeneratedSignalResult result = ArtificialSignalGenerator.generate(activeParams);
            lastResult = result;

            double speedMult = getSpeedMultiplier();

            if (Double.isInfinite(speedMult)) {
                // Instant mode
                finishFeedAndRegister(result);
                return;
            }

            // Start Live Animated Feed across duration
            startLiveFeedMovement(result, speedMult);

        } catch (Exception ex) {
            showStatusError(ex.getMessage());
        }
    }

    private static double getSpeedMultiplier() {
        if (speedCombo == null || speedCombo.getValue() == null) return 1.0;
        return switch (speedCombo.getValue()) {
            case "Fast Motion (2x)" -> 2.0;
            case "Super Fast (5x)" -> 5.0;
            case "Instant (0s)" -> Double.POSITIVE_INFINITY;
            default -> 1.0; // Live Real-Time (1x)
        };
    }

    private static void startLiveFeedMovement(GeneratedSignalResult result, double speedMultiplier) {
        isLiveFeeding = true;
        isPaused = false;
        currentPlaybackTime = 0.0;

        if (generateBtnRef != null) {
            generateBtnRef.setText("■ Stop / Complete");
            generateBtnRef.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 6 16 6 16; -fx-background-radius: 3; -fx-cursor: hand;");
        }
        if (playPauseBtn != null) {
            playPauseBtn.setText("⏸ Pause");
            playPauseBtn.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        }

        double totalDur = activeParams.getDuration();
        if (playbackSlider != null) {
            playbackSlider.setMax(totalDur);
            playbackSlider.setValue(0.0);
        }

        liveFeedStartNano = System.nanoTime();

        if (liveFeedTimer != null) {
            liveFeedTimer.stop();
        }

        liveFeedTimer = new AnimationTimer() {
            private long lastFrameNano = 0;

            @Override
            public void handle(long now) {
                if (now - lastFrameNano < 16_000_000L) {
                    return;
                }
                lastFrameNano = now;

                double elapsedSec = ((now - liveFeedStartNano) / 1_000_000_000.0) * speedMultiplier;
                double currentT = Math.min(elapsedSec, totalDur);
                currentPlaybackTime = currentT;

                renderWaveformAtTime(currentT);

                if (elapsedSec >= totalDur) {
                    stop();
                    finishFeedAndRegister(result);
                }
            }
        };

        showStatusSuccess("● Live signal feeding in progress across " + String.format(Locale.ROOT, "%.2f", totalDur) + " seconds...");
        liveFeedTimer.start();
    }

    private static void renderWaveformAtTime(double time) {
        if (lastResult == null) return;

        if (graphToggleRef != null) {
            graphToggleRef.setSelected(true);
        }
        if (previewHost != null && previewChart != null) {
            previewHost.getChildren().setAll(previewChart);
        }

        double totalDur = activeParams.getDuration();
        double rate = activeParams.getSampleRate();
        double[] allSamples = lastResult.samples();
        int totalN = allSamples.length;

        time = Math.max(0.0, Math.min(time, totalDur));
        currentPlaybackTime = time;

        NumberAxis xAxis = (NumberAxis) previewChart.getXAxis();
        xAxis.setAutoRanging(false);
        xAxis.setLowerBound(0.0);
        xAxis.setUpperBound(totalDur);

        NumberAxis yAxis = (NumberAxis) previewChart.getYAxis();
        if (activeParams != null && activeParams.isA2dEnabled() && activeParams.isA2dUseSliderValue()) {
            applyA2dSliderYAxisBounds(yAxis);
        } else {
            yAxis.setAutoRanging(false);
            double minY = lastResult.min();
            double maxY = lastResult.max();
            double span = maxY - minY;
            double padY = (span < 1e-6) ? (Math.abs(maxY) < 1e-6 ? 1.0 : Math.abs(maxY) * 0.2) : span * 0.15;
            yAxis.setLowerBound(minY - padY);
            yAxis.setUpperBound(maxY + padY);
        }

        int countToShow = (int) Math.round(time * rate);
        countToShow = Math.max(1, Math.min(countToShow, totalN));

        int stride = Math.max(1, countToShow / MAX_CHART_POINTS);
        List<XYChart.Data<Number, Number>> pts = new ArrayList<>(countToShow / stride + 2);
        for (int i = 0; i < countToShow; i += stride) {
            pts.add(new XYChart.Data<>(i / rate, allSamples[i]));
        }
        if ((countToShow - 1) % stride != 0) {
            pts.add(new XYChart.Data<>((countToShow - 1) / rate, allSamples[countToShow - 1]));
        }

        if (liveSeries == null) {
            liveSeries = new XYChart.Series<>();
        }
        liveSeries.setName(activeParams.getSignalName() + " [" + String.format(Locale.ROOT, "%.2f s", time) + "]");
        liveSeries.getData().setAll(pts);
        previewChart.getData().setAll(liveSeries);

        double progress = totalDur > 0 ? time / totalDur : 1.0;
        if (playbackSlider != null && !playbackSlider.isValueChanging()) {
            playbackSlider.setMax(totalDur);
            playbackSlider.setValue(time);
        }
        if (liveFeedStatusLabel != null) {
            String prefix = isPaused ? "⏸ Paused: " : (isLiveFeeding ? "● Feeding: " : "● Time: ");
            liveFeedStatusLabel.setText(String.format(Locale.ROOT,
                    "%s%.2f s / %.2f s (%.0f%%)", prefix, time, totalDur, progress * 100));
        }

        infoCardDuration.setText(String.format(Locale.ROOT, "Duration: %.2f s / %.2f s", time, totalDur));
        infoCardSamples.setText(String.format(Locale.ROOT, "Samples: %,d / %,d", countToShow, totalN));
        infoCardRate.setText(String.format(Locale.ROOT, "Rate: %.0f Hz", rate));
    }

    private static void completeLiveFeedEarly() {
        if (lastResult != null) {
            finishFeedAndRegister(lastResult);
        }
    }

    private static void stopLiveFeedTimer() {
        if (liveFeedTimer != null) {
            liveFeedTimer.stop();
            liveFeedTimer = null;
        }
        isLiveFeeding = false;
        isPaused = false;

        if (playPauseBtn != null) {
            playPauseBtn.setText("▶ Play");
            playPauseBtn.setStyle("-fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        }
        if (generateBtnRef != null) {
            generateBtnRef.setText("Generate Signal");
            generateBtnRef.setStyle("-fx-background-color: #1f6fb2; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 6 18 6 18; -fx-background-radius: 3; -fx-cursor: hand;");
        }
        if (previewChart != null) {
            if (previewChart.getXAxis() != null) {
                previewChart.getXAxis().setAutoRanging(true);
            }
            if (previewChart.getYAxis() != null) {
                previewChart.getYAxis().setAutoRanging(true);
            }
        }
    }

    private static void stepBackward() {
        ensureSignalAvailable();
        if (lastResult == null) return;

        double totalDur = activeParams.getDuration();
        double step = getSelectedStepSize();

        if (isLiveFeeding && !isPaused) {
            pauseLiveFeed();
        }

        if (!isLiveFeeding && !isPaused) {
            isPaused = true;
            if (currentPlaybackTime <= 0) {
                currentPlaybackTime = totalDur;
            }
        }

        currentPlaybackTime = Math.max(0.0, currentPlaybackTime - step);
        renderWaveformAtTime(currentPlaybackTime);
        showStatusSuccess(String.format(Locale.ROOT, "⏮ Stepped backward to %.2f s / %.2f s", currentPlaybackTime, totalDur));
    }

    private static void stepForward() {
        ensureSignalAvailable();
        if (lastResult == null) return;

        double totalDur = activeParams.getDuration();
        double step = getSelectedStepSize();

        if (isLiveFeeding && !isPaused) {
            pauseLiveFeed();
        }

        if (!isLiveFeeding && !isPaused) {
            isPaused = true;
        }

        currentPlaybackTime = Math.min(totalDur, currentPlaybackTime + step);
        renderWaveformAtTime(currentPlaybackTime);
        showStatusSuccess(String.format(Locale.ROOT, "⏭ Stepped forward to %.2f s / %.2f s", currentPlaybackTime, totalDur));

        if (currentPlaybackTime >= totalDur && !isLiveFeeding) {
            showStatusSuccess(String.format(Locale.ROOT, "✓ Reached full duration (%.2f s).", totalDur));
        }
    }

    private static void togglePlayPause() {
        ensureSignalAvailable();
        if (lastResult == null) return;

        if (isLiveFeeding && !isPaused) {
            pauseLiveFeed();
        } else {
            resumeLiveFeed();
        }
    }

    private static void pauseLiveFeed() {
        if (liveFeedTimer != null) {
            liveFeedTimer.stop();
        }
        isPaused = true;
        if (playPauseBtn != null) {
            playPauseBtn.setText("▶ Resume");
            playPauseBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        }
        if (liveFeedStatusLabel != null) {
            liveFeedStatusLabel.setText(String.format(Locale.ROOT,
                    "⏸ Paused: %.2f s / %.2f s", currentPlaybackTime, activeParams.getDuration()));
        }
    }

    private static void resumeLiveFeed() {
        if (lastResult == null) return;
        double totalDur = activeParams.getDuration();
        if (currentPlaybackTime >= totalDur) {
            currentPlaybackTime = 0.0;
        }

        double speedMult = getSpeedMultiplier();
        if (Double.isInfinite(speedMult)) {
            finishFeedAndRegister(lastResult);
            return;
        }

        isLiveFeeding = true;
        isPaused = false;
        if (playPauseBtn != null) {
            playPauseBtn.setText("⏸ Pause");
            playPauseBtn.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-border-radius: 3; -fx-cursor: hand; -fx-font-size: 11px; -fx-font-weight: bold;");
        }
        if (generateBtnRef != null) {
            generateBtnRef.setText("■ Stop / Complete");
            generateBtnRef.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 6 16 6 16; -fx-background-radius: 3; -fx-cursor: hand;");
        }

        liveFeedStartNano = System.nanoTime() - (long) ((currentPlaybackTime / speedMult) * 1_000_000_000.0);

        if (liveFeedTimer != null) {
            liveFeedTimer.stop();
        }

        liveFeedTimer = new AnimationTimer() {
            private long lastFrameNano = 0;

            @Override
            public void handle(long now) {
                if (now - lastFrameNano < 16_000_000L) return;
                lastFrameNano = now;

                double elapsedSec = ((now - liveFeedStartNano) / 1_000_000_000.0) * speedMult;
                double currentT = Math.min(elapsedSec, totalDur);
                currentPlaybackTime = currentT;

                renderWaveformAtTime(currentT);

                if (elapsedSec >= totalDur) {
                    stop();
                    finishFeedAndRegister(lastResult);
                }
            }
        };
        liveFeedTimer.start();
    }

    private static void seekToTime(double time) {
        ensureSignalAvailable();
        if (lastResult == null) return;

        if (isLiveFeeding && !isPaused) {
            pauseLiveFeed();
        }
        renderWaveformAtTime(time);
    }

    private static void ensureSignalAvailable() {
        if (lastResult == null) {
            try {
                readFormIntoParameters(activeParams);
                lastResult = ArtificialSignalGenerator.generate(activeParams);
                currentPlaybackTime = 0.0;
            } catch (Exception ex) {
                showStatusError(ex.getMessage());
            }
        }
    }

    private static double getSelectedStepSize() {
        if (stepSizeCombo == null || stepSizeCombo.getValue() == null) return 0.5;
        return switch (stepSizeCombo.getValue()) {
            case "0.1 s" -> 0.1;
            case "0.25 s" -> 0.25;
            case "0.5 s" -> 0.5;
            case "1.0 s" -> 1.0;
            case "2.0 s" -> 2.0;
            default -> 0.5;
        };
    }

    private static void selectPrevSignal() {
        int idx = signalsTableView.getSelectionModel().getSelectedIndex();
        if (idx > 0) {
            signalsTableView.getSelectionModel().select(idx - 1);
            signalsTableView.scrollTo(idx - 1);
            previewSignal(signalsTableView.getSelectionModel().getSelectedItem());
        }
    }

    private static void selectNextSignal() {
        int idx = signalsTableView.getSelectionModel().getSelectedIndex();
        if (idx >= 0 && idx < generatedSignalsList.size() - 1) {
            signalsTableView.getSelectionModel().select(idx + 1);
            signalsTableView.scrollTo(idx + 1);
            previewSignal(signalsTableView.getSelectionModel().getSelectedItem());
        } else if (idx < 0 && !generatedSignalsList.isEmpty()) {
            signalsTableView.getSelectionModel().select(0);
            signalsTableView.scrollTo(0);
            previewSignal(signalsTableView.getSelectionModel().getSelectedItem());
        }
    }

    private static void finishFeedAndRegister(GeneratedSignalResult result) {
        stopLiveFeedTimer();

        Signal signal = result.toSignal();
        lastGeneratedSignal = signal;

        // Register into SignalRegistry under SENSOR / ARTIFICIAL
        SignalRegistry.add(Domain.SENSOR, Source.ARTIFICIAL, signal);

        // Update full chart, table, metrics
        updateChartView(result.samples(), activeParams.getSampleRate(), signal.name(), activeParams.getSignalType());
        updateSampleTableView(result.samples(), activeParams.getSampleRate());
        updateMetricsView(result);

        currentPlaybackTime = activeParams.getDuration();
        if (playbackSlider != null) {
            playbackSlider.setMax(activeParams.getDuration());
            playbackSlider.setValue(activeParams.getDuration());
        }
        if (liveFeedStatusLabel != null) {
            liveFeedStatusLabel.setText(String.format(Locale.ROOT, "✓ Complete: %.2f s", activeParams.getDuration()));
        }

        // Refresh table and select newly created signal
        refreshSignalsTable();
        signalsTableView.getSelectionModel().select(signal);
        signalsTableView.scrollTo(signal);

        // Increment suggested name
        signalNameCounter++;
        nameField.setText(activeParams.getSignalType().name().toLowerCase(Locale.ROOT) + "_" + signalNameCounter);

        // Print to terminal console
        if (activeIde != null) {
            TerminalManager.println(activeIde, String.format(Locale.ROOT,
                    "[Feed Artificial] Generated signal '%s' (%s, %,d samples @ %.0f Hz, %s) -> Published to SignalRegistry.",
                    signal.name(), signal.id(), signal.length(), signal.sampleRate(), signal.unit()));
        }

        showStatusSuccess(String.format(Locale.ROOT,
                "✓ Generation completed & published '%s' (%s)! Available in Sensors Compare.",
                signal.name(), signal.id()));

        footerLabel.setText(String.format(Locale.ROOT,
                "✓ Live feed completed for '%s' (%s) across %.2f s.",
                signal.name(), signal.id(), activeParams.getDuration()));
    }

    private static void showStatusSuccess(String message) {
        statusBanner.setText(message);
        statusBanner.setStyle("-fx-background-color: rgba(46, 204, 113, 0.15); -fx-text-fill: #2ecc71; -fx-padding: 7 10 7 10; -fx-border-color: #2ecc71; -fx-border-radius: 3; -fx-background-radius: 3; -fx-font-size: 11px; -fx-font-weight: bold;");
        statusBanner.setVisible(true);
        statusBanner.setManaged(true);
    }

    private static void showStatusError(String message) {
        statusBanner.setText("⚠ " + message);
        statusBanner.setStyle("-fx-background-color: rgba(231, 76, 60, 0.18); -fx-text-fill: #e74c3c; -fx-padding: 7 10 7 10; -fx-border-color: #e74c3c; -fx-border-radius: 3; -fx-background-radius: 3; -fx-font-size: 11px; -fx-font-weight: bold;");
        statusBanner.setVisible(true);
        statusBanner.setManaged(true);
        footerLabel.setText("Error: " + message);
    }

    private static void resetParametersToDefaults() {
        stopLiveFeedTimer();
        typeCombo.setValue(SignalType.STEP);
        nameField.setText("Test_Step");
        unitField.setText("V");
        rateCombo.setValue("100");
        durationField.setText("10.0");
        ampField.setText("1.0");
        freqField.setText("1.0");
        phaseField.setText("0.0");
        offsetField.setText("0.0");
        dutySlider.setValue(50);
        dutyLabel.setText("50%");
        stepInitField.setText("0.0");
        stepFinalField.setText("1.0");
        stepTimeField.setText("1.0");
        rampStartField.setText("0.0");
        rampEndField.setText("1.0");
        rampDurField.setText("5.0");
        if (pulseStartField != null) pulseStartField.setText("1.0");
        if (pulseWidthField != null) pulseWidthField.setText("2.0");
        if (decayRateField != null) decayRateField.setText("1.0");
        if (chirpStartField != null) chirpStartField.setText("1.0");
        if (chirpEndField != null) chirpEndField.setText("12.0");
        randMinField.setText("-1.0");
        randMaxField.setText("1.0");
        noiseMeanField.setText("0.0");
        noiseStdDevField.setText("1.0");
        formulaField.setText("A * sin(2 * pi * f * t) + offset");
        csvPathLabel.setText("No CSV file selected");
        csvStatsLabel.setText("");
        if (waveOptionCombo != null) {
            waveOptionCombo.setValue(WaveOption.NONE);
        }
        if (waveFreqField != null) {
            waveFreqField.setText("5.0");
        }
        if (waveAmpField != null) {
            waveAmpField.setText("0.50");
        }
        if (waveAmpSlider != null) {
            waveAmpSlider.setValue(0.50);
        }
        if (noiseOptionCombo != null) {
            noiseOptionCombo.setValue(NoiseOption.NONE);
        }
        if (noiseLevelField != null) {
            noiseLevelField.setText("0.10");
        }
        if (noiseLevelSlider != null) {
            noiseLevelSlider.setValue(0.10);
        }
        if (customOptionCombo != null) {
            customOptionCombo.setValue(CustomOption.NONE);
        }
        if (csvOptionCombo != null) {
            csvOptionCombo.setValue(CsvOption.NONE);
        }
        if (a2dEnableCheck != null) {
            a2dEnableCheck.setSelected(false);
        }
        if (a2dOutputModeCombo != null) {
            a2dOutputModeCombo.setValue("Quantize Waveform → Voltage (float32 V)");
        }
        if (a2dSliderPane != null) {
            a2dSliderPane.resetDefaults();
        }
        updateFormulaContainerVisibility();
        updateCsvContainerVisibility();
        statusBanner.setVisible(false);
        statusBanner.setManaged(false);
        updateCalculatedSamples();
        executePreview();
    }

    // =========================================================================
    // Chart, Table & Metrics Updates
    // =========================================================================

    private static void ensureA2dWaveformMode() {
        if (a2dEnableCheck == null || !a2dEnableCheck.isSelected() || a2dOutputModeCombo == null) {
            return;
        }
        String currentMode = a2dOutputModeCombo.getValue();
        if (currentMode != null && currentMode.contains("Slider Value")) {
            boolean digital = currentMode.contains("uint32");
            String targetMode = digital
                    ? "Quantize Waveform → Digital Codes (uint32)"
                    : "Quantize Waveform → Voltage (float32 V)";
            updatingA2dModeCombo = true;
            try {
                a2dOutputModeCombo.setValue(targetMode);
            } finally {
                updatingA2dModeCombo = false;
            }
            if (unitField != null) {
                unitField.setText(digital ? "counts" : "V");
            }
        }
    }

    private static void applyA2dSliderYAxisBounds(NumberAxis yAxis) {
        if (yAxis == null || activeParams == null) {
            return;
        }
        yAxis.setAutoRanging(false);
        if (activeParams.isA2dOutputDigitalCodes()) {
            long maxCode = NativeSignalBridge.maxDigitalCode(activeParams.getA2dBitDepth());
            double pad = Math.max(0.5, maxCode * 0.05);
            yAxis.setLowerBound(-pad);
            yAxis.setUpperBound(maxCode + pad);
            yAxis.setTickUnit(Math.max(1.0, (double) maxCode / 5.0));
            yAxis.setLabel("Digital Code (uint32)");
        } else {
            double vMin = activeParams.getA2dVMin();
            double vMax = activeParams.getA2dVMax();
            double span = Math.max(1e-4, vMax - vMin);
            double pad = span * 0.05;
            yAxis.setLowerBound(vMin - pad);
            yAxis.setUpperBound(vMax + pad);
            yAxis.setTickUnit(span / 5.0);
            yAxis.setLabel("Quantized Voltage (V)");
        }
    }

    private static void updateChartView(double[] samples, double sampleRate, String name, SignalType type) {
        if (previewChart.getXAxis() instanceof NumberAxis xAxis) {
            xAxis.setAutoRanging(true);
        }
        if (previewChart.getYAxis() instanceof NumberAxis yAxis) {
            if (activeParams != null && activeParams.isA2dEnabled() && activeParams.isA2dUseSliderValue()) {
                applyA2dSliderYAxisBounds(yAxis);
            } else {
                yAxis.setAutoRanging(true);
                String unit = (activeParams != null && activeParams.isA2dEnabled() && activeParams.isA2dOutputDigitalCodes())
                        ? "counts"
                        : (activeParams != null ? activeParams.getUnit() : "V");
                yAxis.setLabel("Value (" + unit + ")");
            }
        }

        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        series.setName(name + " [" + type.getDisplayName() + "]");

        int total = samples.length;
        int stride = Math.max(1, total / MAX_CHART_POINTS);

        List<XYChart.Data<Number, Number>> points = new ArrayList<>(total / stride + 2);
        for (int i = 0; i < total; i += stride) {
            double time = i / sampleRate;
            points.add(new XYChart.Data<>(time, samples[i]));
        }

        series.getData().setAll(points);
        previewChart.getData().setAll(series);
    }

    private static void previewSignal(Signal signal) {
        if (signal == null) return;
        stopLiveFeedTimer();
        lastGeneratedSignal = signal;

        SignalType type = SignalType.fromDisplayName(signal.signalType());
        updateChartView(signal.samples(), signal.sampleRate(), signal.name(), type);
        updateSampleTableView(signal.samples(), signal.sampleRate());

        // Compute metrics
        double[] samples = signal.samples();
        double peak = 0.0, sum = 0.0, sumSq = 0.0;
        for (double s : samples) {
            double abs = Math.abs(s);
            if (abs > peak) peak = abs;
            sum += s;
            sumSq += s * s;
        }
        int n = samples.length;
        double rms = Math.sqrt(sumSq / n);

        infoCardSamples.setText(String.format(Locale.ROOT, "Samples: %,d", n));
        infoCardDuration.setText(String.format(Locale.ROOT, "Duration: %.2f s", signal.duration()));
        infoCardRate.setText(String.format(Locale.ROOT, "Rate: %.0f Hz", signal.sampleRate()));
        infoCardPeak.setText(String.format(Locale.ROOT, "Peak: %.3f %s", peak, signal.unit()));
        infoCardRms.setText(String.format(Locale.ROOT, "RMS: %.3f", rms));

        currentPlaybackTime = signal.duration();
        if (playbackSlider != null) {
            playbackSlider.setMax(signal.duration());
            playbackSlider.setValue(signal.duration());
        }
        if (liveFeedStatusLabel != null) {
            liveFeedStatusLabel.setText(String.format(Locale.ROOT, "● Loaded: %.2f s", signal.duration()));
        }

        showStatusSuccess("Loaded '" + signal.name() + "' (" + signal.id() + ") into preview.");
    }

    private static void loadSignalIntoForm(Signal signal) {
        if (signal == null) return;
        stopLiveFeedTimer();
        nameField.setText(signal.name() + "_copy");
        unitField.setText(signal.unit());
        rateCombo.setValue(String.format(Locale.ROOT, "%.0f", signal.sampleRate()));
        durationField.setText(String.format(Locale.ROOT, "%.2f", signal.duration()));

        SignalType type = SignalType.fromDisplayName(signal.signalType());
        typeCombo.setValue(type);

        if (signal.amplitude() != null) {
            ampField.setText(String.format(Locale.ROOT, "%.3f", signal.amplitude()));
        }
        if (signal.frequency() != null) {
            freqField.setText(String.format(Locale.ROOT, "%.3f", signal.frequency()));
        }

        executePreview();
        showStatusSuccess("Loaded parameters from '" + signal.name() + "' for regeneration.");
    }

    private static void updateSampleTableView(double[] samples, double rate) {
        int count = Math.min(samples.length, MAX_TABLE_PREVIEW);
        List<SampleRow> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            rows.add(new SampleRow(i, i / rate, samples[i]));
        }
        sampleTableView.setItems(FXCollections.observableArrayList(rows));
    }

    private static void updateMetricsView(GeneratedSignalResult result) {
        infoCardSamples.setText(String.format(Locale.ROOT, "Samples: %,d", result.samples().length));
        infoCardDuration.setText(String.format(Locale.ROOT, "Duration: %.2f s", result.parameters().getDuration()));
        infoCardRate.setText(String.format(Locale.ROOT, "Rate: %.0f Hz", result.parameters().getSampleRate()));
        infoCardPeak.setText(String.format(Locale.ROOT, "Peak: %.3f %s", result.peak(), result.parameters().getUnit()));
        infoCardRms.setText(String.format(Locale.ROOT, "RMS: %.3f", result.rms()));

        if (infoCardWave != null) {
            WaveOption wOpt = result.parameters().getWaveOption();
            if (wOpt != null && wOpt != WaveOption.NONE && result.parameters().getWaveAmplitude() > 0) {
                infoCardWave.setText(String.format(Locale.ROOT, "Wave: +%.2f %s (%s, %.1fHz)",
                        result.parameters().getWaveAmplitude(),
                        result.parameters().getUnit(),
                        wOpt.getDisplayName(),
                        result.parameters().getWaveFrequency()));
                infoCardWave.setStyle("-fx-background-color: rgba(52,152,219,0.25); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #5cb3f0; -fx-font-weight: bold;");
            } else {
                infoCardWave.setText("Wave: Base Only");
                infoCardWave.setStyle("-fx-background-color: rgba(0,0,0,0.2); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #dfe4e9;");
            }
        }

        if (infoCardNoise != null) {
            NoiseOption opt = result.parameters().getNoiseOption();
            if (opt != null && opt != NoiseOption.NONE && result.parameters().getNoiseLevel() > 0) {
                infoCardNoise.setText(String.format(Locale.ROOT, "Noise: ±%.2f %s (%s)",
                        result.parameters().getNoiseLevel(),
                        result.parameters().getUnit(),
                        opt.getDisplayName()));
                infoCardNoise.setStyle("-fx-background-color: rgba(230,126,34,0.25); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #f39c12; -fx-font-weight: bold;");
            } else {
                infoCardNoise.setText("Noise: None");
                infoCardNoise.setStyle("-fx-background-color: rgba(0,0,0,0.2); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #dfe4e9;");
            }
        }

        if (infoCardFormula != null) {
            if (result.parameters().isCustomActive()) {
                String expr = result.parameters().getFormula();
                if (expr != null && expr.length() > 20) expr = expr.substring(0, 18) + "..";
                infoCardFormula.setText("Formula: " + (expr != null ? expr : ""));
                infoCardFormula.setStyle("-fx-background-color: rgba(142,68,173,0.25); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #bb8fce; -fx-font-weight: bold;");
            } else {
                infoCardFormula.setText("Formula: None");
                infoCardFormula.setStyle("-fx-background-color: rgba(0,0,0,0.2); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #dfe4e9;");
            }
        }

        if (infoCardCsv != null) {
            if (result.parameters().isCsvActive()) {
                String fname = result.parameters().getCsvFile() != null ? result.parameters().getCsvFile().getName() : "Loaded";
                infoCardCsv.setText("CSV: " + fname);
                infoCardCsv.setStyle("-fx-background-color: rgba(39,174,96,0.25); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #2ecc71; -fx-font-weight: bold;");
            } else {
                infoCardCsv.setText("CSV: None");
                infoCardCsv.setStyle("-fx-background-color: rgba(0,0,0,0.2); -fx-padding: 3 8 3 8; -fx-background-radius: 3; -fx-font-size: 11px; -fx-text-fill: #dfe4e9;");
            }
        }
    }

    private static void refreshSignalsTable() {
        List<Signal> list = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
        generatedSignalsList.setAll(list);
    }

    private static void deleteSignalWithConfirmation(Signal signal) {
        Alert alert = new Alert(AlertType.CONFIRMATION);
        alert.setTitle("Delete Signal");
        alert.setHeaderText("Delete '" + signal.name() + "' (" + signal.id() + ")?");
        alert.setContentText("Are you sure you want to remove this signal from the project? It will be deleted from SignalRegistry and cannot be recovered.");

        if (window != null) {
            alert.initOwner(window);
        }

        Optional<ButtonType> res = alert.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            SignalRegistry.remove(Domain.SENSOR, Source.ARTIFICIAL, signal);
            refreshSignalsTable();
            if (!generatedSignalsList.isEmpty()) {
                Signal nextSel = generatedSignalsList.get(Math.max(0, generatedSignalsList.size() - 1));
                signalsTableView.getSelectionModel().select(nextSel);
                previewSignal(nextSel);
                loadSignalIntoForm(nextSel);
            }
            if (activeIde != null) {
                TerminalManager.println(activeIde, "[Feed Artificial] Removed signal: '" + signal.name() + "' (" + signal.id() + ")");
            }
            showStatusSuccess("Deleted signal '" + signal.name() + "'.");
            footerLabel.setText("Deleted signal '" + signal.name() + "' from registry.");
        }
    }

    private static void openCompareWindow() {
        List<Signal> artificialSignals = SignalRegistry.list(Domain.SENSOR, Source.ARTIFICIAL);
        List<Signal> realSignals = SignalRegistry.list(Domain.SENSOR, Source.REAL);

        Signal art = (signalsTableView != null && signalsTableView.getSelectionModel().getSelectedItem() != null)
                ? signalsTableView.getSelectionModel().getSelectedItem()
                : (artificialSignals.isEmpty() ? null : artificialSignals.get(artificialSignals.size() - 1));

        Signal real = realSignals.isEmpty() ? null : realSignals.get(0);

        if (art != null && real != null) {
            UI_Signal_SensorCompare_Main.open(activeIde, art, real);
        } else if (art == null) {
            showStatusError("No artificial signal available to compare. Click 'Generate Signal' first.");
        } else {
            showStatusError("No real sensor signal found in registry to compare against.");
        }
    }

    private static void applyWindowIcon(Stage stage) {
        try (InputStream in = UI_Signal_FeedArtificial_Main.class.getResourceAsStream(ICON_PATH)) {
            if (in == null) return;
            Image icon = new Image(in);
            if (!icon.isError()) {
                stage.getIcons().add(icon);
            }
        } catch (Exception ignored) {
        }
    }

    // =========================================================================
    // Table Row Model
    // =========================================================================

    public record SampleRow(int index, double time, double value) {
        public String timeStr() {
            return String.format(Locale.ROOT, "%.4f", time);
        }

        public String valueStr() {
            return String.format(Locale.ROOT, "%.4f", value);
        }
    }
}
