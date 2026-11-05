package ui;


public final class Launcher {

    private Launcher() {
    }

    /**
     * @param args forwarded to the JavaFX application
     */
    public static void main(String[] args) {
        System.setProperty("HDF5_USE_FILE_LOCKING", "FALSE");
        UI_Main.main(args);
    }
}
