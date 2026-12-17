package ui.editor.signalTab.nativebridge;

import java.util.Locale;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Reusable bidirectional A2D / D2A control card matching the specification:
 * <ul>
 *   <li>Configurable resolution (8, 12, 16, 24, 32-bit) and [Vmin, Vmax] range</li>
 *   <li>Digital Value slider + exact numeric box (0 .. 2^N - 1)</li>
 *   <li>Analog Voltage slider + exact numeric box (Vmin .. Vmax)</li>
 *   <li>Bidirectional synchronization via C++ NativeSignalBridge</li>
 * </ul>
 */
public class AdcDacSliderPane extends VBox {

    @FunctionalInterface
    public interface ChangeListener {
        void onChanged(int bitDepth, float vMin, float vMax, float voltage, long digitalCode);
    }

    private final ComboBox<Integer> bitDepthCombo;
    private final TextField vMinField;
    private final TextField vMaxField;

    private final Slider digitalSlider;
    private final TextField digitalValueField;
    private final Label digitalMinLabel;
    private final Label digitalMaxLabel;
    private final Label hexBadge;

    private final Slider voltageSlider;
    private final TextField voltageValueField;
    private final Label voltageMinLabel;
    private final Label voltageMaxLabel;

    private final Label formulaReadoutLabel;

    private boolean updatingSync = false;
    private ChangeListener changeListener;

    public AdcDacSliderPane(String headerTitle) {
        super(6);
        setPadding(new Insets(8));
        setStyle("-fx-background-color: rgba(92,179,240,0.08); -fx-border-color: #3e5062; -fx-border-radius: 4; -fx-background-radius: 4;");

        Label header = new Label(headerTitle);
        header.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: #1f6fb2;");

        // Bit depth + Voltage range row
        Label bitsLbl = new Label("Bits:");
        bitsLbl.getStyleClass().add("signal-compare-controls-label");
        bitDepthCombo = new ComboBox<>();
        bitDepthCombo.getItems().addAll(2, 3, 4, 6, 8, 12, 16, 24, 32);
        bitDepthCombo.setValue(8);
        bitDepthCombo.setPrefWidth(68);

        Label minLbl = new Label("Vmin:");
        minLbl.getStyleClass().add("signal-compare-controls-label");
        vMinField = new TextField("0.0");
        vMinField.setPrefWidth(50);

        Label maxLbl = new Label("Vmax:");
        maxLbl.getStyleClass().add("signal-compare-controls-label");
        vMaxField = new TextField("5.0");
        vMaxField.setPrefWidth(50);

        HBox configRow = new HBox(6, bitsLbl, bitDepthCombo, minLbl, vMinField, maxLbl, vMaxField);
        configRow.setAlignment(Pos.CENTER_LEFT);

        // Digital Value Slider section
        Label digTitle = new Label("Digital Value (uint32):");
        digTitle.getStyleClass().add("signal-compare-controls-label");
        digTitle.setStyle("-fx-font-weight: bold;");
        digitalValueField = new TextField("128");
        digitalValueField.setPrefWidth(92);
        hexBadge = new Label("0x80");
        hexBadge.setStyle("-fx-font-size: 10px; -fx-background-color: #2b3947; -fx-text-fill: #5cb3f0; -fx-padding: 2 6 2 6; -fx-background-radius: 3;");
        HBox digHeaderRow = new HBox(6, digTitle, digitalValueField, hexBadge);
        digHeaderRow.setAlignment(Pos.CENTER_LEFT);

        digitalSlider = new Slider(0, 255, 128);
        digitalSlider.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(digitalSlider, Priority.ALWAYS);

        digitalMinLabel = new Label("0");
        digitalMinLabel.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #64748b;");
        digitalMaxLabel = new Label("255");
        digitalMaxLabel.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #64748b;");
        HBox digBoundsRow = new HBox(digitalMinLabel, new javafx.scene.layout.Region(), digitalMaxLabel);
        HBox.setHgrow(digBoundsRow.getChildren().get(1), Priority.ALWAYS);

        // Analog Voltage Slider section
        Label voltTitle = new Label("Voltage (float32 V):");
        voltTitle.getStyleClass().add("signal-compare-controls-label");
        voltTitle.setStyle("-fx-font-weight: bold;");
        voltageValueField = new TextField("2.510");
        voltageValueField.setPrefWidth(72);
        Label vUnitLbl = new Label("V");
        vUnitLbl.getStyleClass().add("signal-compare-controls-label");
        HBox voltHeaderRow = new HBox(6, voltTitle, voltageValueField, vUnitLbl);
        voltHeaderRow.setAlignment(Pos.CENTER_LEFT);

        voltageSlider = new Slider(0.0, 5.0, 2.51);
        voltageSlider.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(voltageSlider, Priority.ALWAYS);

        voltageMinLabel = new Label("0.0 V");
        voltageMinLabel.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #64748b;");
        voltageMaxLabel = new Label("5.0 V");
        voltageMaxLabel.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #64748b;");
        HBox voltBoundsRow = new HBox(voltageMinLabel, new javafx.scene.layout.Region(), voltageMaxLabel);
        HBox.setHgrow(voltBoundsRow.getChildren().get(1), Priority.ALWAYS);

        formulaReadoutLabel = new Label("Sync: 2.510 V ↔ Code 128 (8-bit)");
        formulaReadoutLabel.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #1e8449;");

        GridPane slidersBox = new GridPane();
        slidersBox.setVgap(3);
        slidersBox.add(digHeaderRow, 0, 0);
        slidersBox.add(digitalSlider, 0, 1);
        slidersBox.add(digBoundsRow, 0, 2);
        slidersBox.add(voltHeaderRow, 0, 3);
        slidersBox.add(voltageSlider, 0, 4);
        slidersBox.add(voltBoundsRow, 0, 5);

        getChildren().addAll(header, configRow, slidersBox, formulaReadoutLabel);

        wireEvents();
        refreshRangeAndSyncFromVoltage(2.5f);
    }

    private void wireEvents() {
        bitDepthCombo.valueProperty().addListener((o, ov, nv) -> {
            if (!updatingSync) {
                refreshRangeAndSyncFromVoltage(getVoltage());
            }
        });

        vMinField.textProperty().addListener((o, ov, nv) -> {
            if (!updatingSync && getVMax() > getVMin()) {
                refreshRangeAndSyncFromVoltage(clampVoltage(getVoltage()));
            }
        });

        vMaxField.textProperty().addListener((o, ov, nv) -> {
            if (!updatingSync && getVMax() > getVMin()) {
                refreshRangeAndSyncFromVoltage(clampVoltage(getVoltage()));
            }
        });

        voltageSlider.valueProperty().addListener((o, ov, nv) -> {
            if (!updatingSync && nv != null) {
                syncFromVoltage(nv.floatValue());
            }
        });

        voltageValueField.setOnAction(e -> applyTypedVoltage());
        voltageValueField.focusedProperty().addListener((o, ov, focused) -> {
            if (!focused) applyTypedVoltage();
        });

        digitalSlider.valueProperty().addListener((o, ov, nv) -> {
            if (!updatingSync && nv != null) {
                syncFromDigitalCode(Math.round(nv.doubleValue()));
            }
        });

        digitalValueField.setOnAction(e -> applyTypedDigitalCode());
        digitalValueField.focusedProperty().addListener((o, ov, focused) -> {
            if (!focused) applyTypedDigitalCode();
        });
    }

    private void applyTypedVoltage() {
        if (updatingSync) return;
        try {
            float v = Float.parseFloat(voltageValueField.getText().trim());
            syncFromVoltage(clampVoltage(v));
        } catch (Exception ignored) {
        }
    }

    private void applyTypedDigitalCode() {
        if (updatingSync) return;
        try {
            long c = Long.parseLong(digitalValueField.getText().trim());
            long maxC = NativeSignalBridge.maxDigitalCode(getBitDepth());
            syncFromDigitalCode(Math.max(0L, Math.min(maxC, c)));
        } catch (Exception ignored) {
        }
    }

    private void refreshRangeAndSyncFromVoltage(float voltage) {
        updatingSync = true;
        try {
            int bits = getBitDepth();
            float vMin = getVMin();
            float vMax = getVMax();
            long maxCode = NativeSignalBridge.maxDigitalCode(bits);

            digitalSlider.setMin(0.0);
            digitalSlider.setMax((double) maxCode);
            digitalMinLabel.setText("0");
            digitalMaxLabel.setText(String.valueOf(maxCode));

            voltageSlider.setMin(vMin);
            voltageSlider.setMax(vMax);
            voltageMinLabel.setText(String.format(Locale.ROOT, "%.2f V", vMin));
            voltageMaxLabel.setText(String.format(Locale.ROOT, "%.2f V", vMax));
        } finally {
            updatingSync = false;
        }
        syncFromVoltage(clampVoltage(voltage));
    }

    public void syncFromVoltage(float voltage) {
        if (updatingSync) return;
        updatingSync = true;
        float vMin = getVMin();
        float vMax = getVMax();
        int bits = getBitDepth();
        float clampedV = clampVoltage(voltage);
        long code = NativeSignalBridge.voltageToCodeUnsigned(clampedV, vMin, vMax, bits);
        try {
            voltageSlider.setValue(clampedV);
            voltageValueField.setText(String.format(Locale.ROOT, "%.3f", clampedV));
            digitalSlider.setValue((double) code);
            digitalValueField.setText(String.valueOf(code));
            hexBadge.setText("0x" + Long.toHexString(code).toUpperCase(Locale.ROOT));
            formulaReadoutLabel.setText(String.format(Locale.ROOT, "Sync: %.3f V ↔ Code %d (%d-bit)", clampedV, code, bits));
        } finally {
            updatingSync = false;
        }
        notifyListener(bits, vMin, vMax, clampedV, code);
    }

    public void syncFromDigitalCode(long code) {
        if (updatingSync) return;
        updatingSync = true;
        float vMin = getVMin();
        float vMax = getVMax();
        int bits = getBitDepth();
        long maxCode = NativeSignalBridge.maxDigitalCode(bits);
        long clampedCode = Math.max(0L, Math.min(maxCode, code));
        float voltage = NativeSignalBridge.codeToVoltage(clampedCode, vMin, vMax, bits);
        try {
            digitalSlider.setValue((double) clampedCode);
            digitalValueField.setText(String.valueOf(clampedCode));
            hexBadge.setText("0x" + Long.toHexString(clampedCode).toUpperCase(Locale.ROOT));
            voltageSlider.setValue(voltage);
            voltageValueField.setText(String.format(Locale.ROOT, "%.3f", voltage));
            formulaReadoutLabel.setText(String.format(Locale.ROOT, "Sync: %.3f V ↔ Code %d (%d-bit)", voltage, clampedCode, bits));
        } finally {
            updatingSync = false;
        }
        notifyListener(bits, vMin, vMax, voltage, clampedCode);
    }

    /**
     * Updates live readout indicators during background acquisition without firing user-change events.
     */
    public void displayLiveTelemetry(float voltage, long code) {
        if (updatingSync) return;
        updatingSync = true;
        try {
            int bits = getBitDepth();
            voltageValueField.setText(String.format(Locale.ROOT, "%.3f", voltage));
            voltageSlider.setValue(clampVoltage(voltage));
            digitalValueField.setText(String.valueOf(code));
            digitalSlider.setValue((double) code);
            hexBadge.setText("0x" + Long.toHexString(code).toUpperCase(Locale.ROOT));
            formulaReadoutLabel.setText(String.format(Locale.ROOT, "Live: %.3f V ↔ Code %d (%d-bit)", voltage, code, bits));
        } finally {
            updatingSync = false;
        }
    }

    private void notifyListener(int bits, float vMin, float vMax, float voltage, long code) {
        if (changeListener != null) {
            changeListener.onChanged(bits, vMin, vMax, voltage, code);
        }
    }

    public void setOnValueChanged(ChangeListener listener) {
        this.changeListener = listener;
    }

    public void resetDefaults() {
        updatingSync = true;
        try {
            bitDepthCombo.setValue(8);
            vMinField.setText("0.0");
            vMaxField.setText("5.0");
        } finally {
            updatingSync = false;
        }
        refreshRangeAndSyncFromVoltage(2.5f);
    }

    public int getBitDepth() {
        return (bitDepthCombo.getValue() != null) ? bitDepthCombo.getValue() : 8;
    }

    public float getVMin() {
        try {
            return Float.parseFloat(vMinField.getText().trim());
        } catch (Exception ignored) {
            return 0.0f;
        }
    }

    public float getVMax() {
        try {
            float max = Float.parseFloat(vMaxField.getText().trim());
            float min = getVMin();
            return (max > min) ? max : (min + 5.0f);
        } catch (Exception ignored) {
            return getVMin() + 5.0f;
        }
    }

    public float getVoltage() {
        return clampVoltage((float) voltageSlider.getValue());
    }

    public long getDigitalCode() {
        return Math.round(digitalSlider.getValue());
    }

    private float clampVoltage(float v) {
        float min = getVMin();
        float max = getVMax();
        if (Float.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }
}
