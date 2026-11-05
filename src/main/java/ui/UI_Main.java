package ui;

import java.io.InputStream;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ui.ribbon_interface.tool_bar.RibbonLayout;
import ui.ribbon_interface.tool_bar.SignalRibbon;
import ui.ui_functions.tools.SignalIcons;

/**
 * Standalone host for the Signals ribbon band.
 *
 * <h2>What this class is</h2>
 *
 * <p>
 * A harness, not a product file. In the parent application {@code UI_Main} is
 * the whole IDE: editor tabs, project tree, variable explorer, six ribbon tabs,
 * terminal, theme manager. This version keeps only what the Signals band
 * actually reaches for, which is a surprisingly short list:
 * </p>
 *
 * <ul>
 * <li>{@link #stage} -- the compare and placeholder windows own themselves to
 * it and copy its stylesheets, so they follow the active theme</li>
 * <li>{@link #console} -- where {@code TerminalManager} writes</li>
 * </ul>
 *
 * <p>
 * Everything else on screen here (the tab strip, the theme toggle, the
 * workspace placeholder, the command window) exists so the band has somewhere
 * to live and so a theme switch can be exercised. None of it ships back.
 * </p>
 *
 * <h2>What that means for the work</h2>
 *
 * <p>
 * At integration this file and {@code Launcher} are deleted, and the product's
 * own {@code UI_Main} takes over -- it already declares {@code stage} and
 * {@code console} with these same names and types. So: change anything under
 * {@code ui.editor.signalTab}, {@code ui.ribbon_interface} and
 * {@code ui.ui_functions.tools} freely, and treat this file as scaffolding. If
 * a new feature needs something from {@code UI_Main} that is not here, add the
 * field, but flag it -- the real class has to be able to satisfy it too.
 * </p>
 */
public final class UI_Main extends Application {

    /** Classpath location of the two theme sheets. */
    private static final String LIGHT_THEME = "/themes/light.css";
    private static final String DARK_THEME = "/themes/dark.css";

    private static final String WINDOW_ICON = "/icons/ic_18_nc.PNG";

    /** Navy of the tab strip, matching {@code ToolbarState.BG} upstream. */
    private static final String NAVY_BLUE = "#004073";

    /**
     * The primary stage. Product windows own themselves to it and read its
     * stylesheets, so the field name and type match the parent application.
     */
    public Stage stage;

    /**
     * The command window. {@code TerminalManager.println} writes here; in the
     * parent application this is the IDE's console.
     */
    public TextArea console;

    /** The Signals band itself, built by {@code SignalRibbon}. */
    public ToolBar signalTB;

    private Scene scene;
    private boolean darkTheme;

    /**
     * @param args ignored
     */
    public static void main(String[] args) {
        System.setProperty("HDF5_USE_FILE_LOCKING", "FALSE");
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;

        VBox root = new VBox();
        root.setFillWidth(true);

        ToolBar tabStrip = buildTabStrip();

        // The band lives in a StackPane carrying .menu-panel, exactly as the
        // product does, so the panel colour behind it comes from the theme
        // rather than from anything set here.
        signalTB = SignalRibbon.build(this);
        StackPane bandHost = new StackPane(signalTB);
        bandHost.getStyleClass().add("menu-panel");
        bandHost.setMinHeight(RibbonLayout.ROW_HEIGHT);
        bandHost.setPrefHeight(RibbonLayout.ROW_HEIGHT);

        root.getChildren().addAll(tabStrip, bandHost, buildWorkspace(), buildConsole());

        scene = new Scene(root, 1180, 720);
        applyTheme(false);

        primaryStage.setTitle("Neural Code -- Signals (standalone UI)");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(560);
        applyWindowIcon(primaryStage);
        primaryStage.show();

        println("Signals standalone UI started. Every button opens a placeholder "
                + "window except Compare, which is live.");
    }

    // =====================================================================
    // Harness chrome
    // =====================================================================

    /**
     * The navy strip above the band. One tab, since one tab is the whole scope
     * of this hand-off, plus the theme toggle on the right so both palettes
     * can be checked without a rebuild.
     */
    private ToolBar buildTabStrip() {
        ToggleButton signals = new ToggleButton("Signals");
        signals.setToggleGroup(new ToggleGroup());
        signals.getStyleClass().add("ribbon-tab");
        signals.setFocusTraversable(false);
        signals.setSelected(true);
        // Nothing to switch to, so a click must not be able to deselect it.
        signals.setOnAction(e -> signals.setSelected(true));

        ToggleButton theme = new ToggleButton("Dark theme");
        theme.getStyleClass().add("harness-toggle");
        theme.setFocusTraversable(false);
        theme.setTooltip(new Tooltip("Switch between light.css and dark.css"));
        theme.setOnAction(e -> {
            applyTheme(theme.isSelected());
            theme.setText(theme.isSelected() ? "Light theme" : "Dark theme");
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox row = new HBox(6, signals, spacer, theme);
        row.setAlignment(Pos.CENTER_LEFT);

        ToolBar strip = new ToolBar(row);
        strip.setMinHeight(28);
        strip.setPrefHeight(28);
        strip.setMaxHeight(28);
        strip.setStyle(
                "-fx-background-color: " + NAVY_BLUE + ";"
                        + "-fx-background-insets: 0;"
                        + "-fx-padding: 2 8 2 8;"
                        + "-fx-border-color: transparent;");
        row.prefWidthProperty().bind(strip.widthProperty().subtract(20));
        return strip;
    }

    /**
     * Stands in for the editor and explorer panels. Purely so the band is not
     * floating above nothing.
     */
    private Region buildWorkspace() {
        Label note = new Label("Workspace area\n\n"
                + "In the full application the editor, project tree and variable\n"
                + "explorer sit here. Out of scope for this hand-off.");
        note.setStyle("-fx-text-fill: #8a939c; -fx-font-size: 12px;");
        note.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        StackPane pane = new StackPane(note);
        pane.getStyleClass().add("harness-workspace");
        pane.setMinHeight(180);
        VBox.setVgrow(pane, Priority.ALWAYS);
        return pane;
    }

    /**
     * The command window. Read-only: nothing here takes typed input.
     */
    private Region buildConsole() {
        Label caption = new Label("Command Window");
        caption.getStyleClass().add("harness-console-caption");
        caption.setMaxWidth(Double.MAX_VALUE);
        caption.setPadding(new Insets(4, 10, 4, 10));

        console = new TextArea();
        console.setEditable(false);
        console.setWrapText(true);
        console.getStyleClass().add("console-area");
        console.setPrefRowCount(6);
        VBox.setVgrow(console, Priority.ALWAYS);

        VBox box = new VBox(caption, console);
        box.setMinHeight(150);
        box.setPrefHeight(150);
        box.setMaxHeight(150);
        return box;
    }

    // =====================================================================
    // Theme
    // =====================================================================

    /**
     * Swaps the stylesheet and re-points the Signals icon set.
     *
     * <p>
     * The second half is the part that is easy to forget: the icons ship twice,
     * once in a dark ink and once in a light one, and
     * {@code SignalIcons.setDarkTheme} is what re-points the views already on
     * screen. In the product this call lives in {@code ThemeManager}.
     * </p>
     *
     * @param dark true for dark.css
     */
    public void applyTheme(boolean dark) {
        this.darkTheme = dark;
        String sheet = dark ? DARK_THEME : LIGHT_THEME;

        var url = getClass().getResource(sheet);
        if (url == null) {
            System.err.println("Theme not found on classpath: " + sheet);
            return;
        }
        scene.getStylesheets().setAll(url.toExternalForm());
        SignalIcons.setDarkTheme(dark);
    }

    /**
     * @return true if dark.css is currently applied
     */
    public boolean isDarkTheme() {
        return darkTheme;
    }

    // =====================================================================
    // Console
    // =====================================================================

    /**
     * Appends one line to the command window. Prefer
     * {@code TerminalManager.println(ide, text)} from product code, which is
     * the call the parent application also understands.
     *
     * @param message the line to append
     */
    public void println(String message) {
        if (console != null) {
            console.appendText(message + "\n");
        } else {
            System.out.println(message);
        }
    }

    private void applyWindowIcon(Stage target) {
        try (InputStream in = UI_Main.class.getResourceAsStream(WINDOW_ICON)) {
            if (in == null) {
                return;
            }
            Image icon = new Image(in);
            if (!icon.isError()) {
                target.getIcons().add(icon);
            }
        } catch (Exception ex) {
            System.err.println("Failed to load window icon: " + ex.getMessage());
        }
    }
}
