package ui.editor.signalTab.generators;

import java.io.File;
import java.io.IOException;

/**
 * Generates/replays an artificial signal by reading data rows from a CSV file.
 */
public class CsvSignalGenerator implements SignalGenerator {

    @Override
    public double[] generate(SignalParameters params) throws Exception {
        File file = params.getCsvFile();
        if (file == null) {
            throw new IllegalArgumentException("No CSV file specified for replay.");
        }
        if (!file.exists() || !file.isFile()) {
            throw new IOException("CSV file not found: " + file.getAbsolutePath());
        }

        double fallbackRate = params.getSampleRate();
        SignalCsvUtil.CsvSignalData data = SignalCsvUtil.readFromCsv(file, fallbackRate);

        // Update parameters with detected rates
        params.setSampleRate(data.sampleRate());
        params.setDuration(data.duration());

        return data.samples();
    }
}
