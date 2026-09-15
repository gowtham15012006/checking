package ui.editor.signalTab.generators;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileWriter;
import java.nio.file.Path;

import ui.editor.signalTab.SignalRegistry.Signal;

import static org.junit.jupiter.api.Assertions.*;

public class SignalCsvUtilTest {

    @Test
    public void testExportAndReplayCsv(@TempDir Path tempDir) throws Exception {
        File csvFile = tempDir.resolve("test_export.csv").toFile();

        double[] data = new double[]{0.0, 1.5, 3.0, 1.5, 0.0};
        Signal signal = new Signal("TestSig", 10.0, data, "V", false);

        SignalCsvUtil.exportToCsv(csvFile, signal);
        assertTrue(csvFile.exists());
        assertTrue(csvFile.length() > 0);

        // Now read it back
        SignalCsvUtil.CsvSignalData replayed = SignalCsvUtil.readFromCsv(csvFile, 10.0);
        assertEquals(5, replayed.sampleCount());
        assertEquals(10.0, replayed.sampleRate(), 0.01);
        assertEquals(0.0, replayed.samples()[0], 1e-6);
        assertEquals(3.0, replayed.samples()[2], 1e-6);
    }

    @Test
    public void testCsvWithHeaderAndComments(@TempDir Path tempDir) throws Exception {
        File file = tempDir.resolve("sample.csv").toFile();
        try (FileWriter w = new FileWriter(file)) {
            w.write("# Sensor Recording\n");
            w.write("// Comment line\n");
            w.write("time,value\n");
            w.write("0.00,10.2\n");
            w.write("0.01,10.4\n");
            w.write("0.02,10.8\n");
            w.write("0.03,11.1\n");
        }

        SignalCsvUtil.CsvSignalData data = SignalCsvUtil.readFromCsv(file, 100.0);
        assertEquals(4, data.sampleCount());
        // Sample rate: 3 intervals over 0.03 s = 100 Hz
        assertEquals(100.0, data.sampleRate(), 1.0);
        assertEquals(10.2, data.samples()[0], 1e-6);
        assertEquals(11.1, data.samples()[3], 1e-6);
    }
}
