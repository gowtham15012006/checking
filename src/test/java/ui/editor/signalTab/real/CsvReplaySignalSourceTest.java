package ui.editor.signalTab.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CsvReplaySignalSourceTest {

    @Test
    void testReplayWithTemporaryCsvFile(@TempDir File tempDir) throws Exception {
        File csv = new File(tempDir, "test_feed.csv");
        try (FileWriter writer = new FileWriter(csv)) {
            writer.write("# Recorded sensor test\n");
            writer.write("time,value\n");
            writer.write("0.000,10.5\n");
            writer.write("0.010,12.0\n");
            writer.write("0.020,15.5\n");
            writer.write("0.030,20.0\n");
        }

        CsvReplaySignalSource source = new CsvReplaySignalSource(csv, 0.0, 100.0);
        assertEquals(RealSourceType.CSV_REPLAY, source.getSourceType());

        var data = source.loadAndValidate();
        assertNotNull(data);
        assertEquals(4, data.sampleCount());
        assertEquals(10.5, data.samples()[0]);
        assertEquals(20.0, data.samples()[3]);

        List<Double> receivedSamples = new ArrayList<>();
        source.start((t, val) -> receivedSamples.add(val), null);

        // Allow instant replay thread to complete
        Thread.sleep(100);

        assertEquals(4, receivedSamples.size());
        assertEquals(10.5, receivedSamples.get(0));
        assertEquals(20.0, receivedSamples.get(3));
    }

    @Test
    void testMissingCsvFile() {
        File missing = new File("non_existent_path_404.csv");
        CsvReplaySignalSource source = new CsvReplaySignalSource(missing);
        SourceAvailability avail = source.checkAvailability();
        assertEquals(SourceAvailability.Status.UNAVAILABLE, avail.status());
        assertThrows(Exception.class, source::loadAndValidate);
    }
}
