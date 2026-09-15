package ui.editor.signalTab.generators;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ui.editor.signalTab.SignalRegistry.Signal;

/**
 * Utility for exporting signals to CSV and parsing CSV files for signal replay.
 */
public final class SignalCsvUtil {

    public record CsvSignalData(double[] samples, double sampleRate, int sampleCount, double duration) {
    }

    private SignalCsvUtil() {
    }

    /**
     * Exports a Signal object to a CSV file with metadata header comments.
     *
     * @param file   destination CSV file
     * @param signal signal to export
     * @throws IOException if writing fails
     */
    public static void exportToCsv(File file, Signal signal) throws IOException {
        if (file == null) {
            throw new IllegalArgumentException("Destination file cannot be null.");
        }
        if (signal == null) {
            throw new IllegalArgumentException("Signal cannot be null.");
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            writer.write("# Signals Application CSV Export\n");
            writer.write("# ID: " + signal.id() + "\n");
            writer.write("# Name: " + signal.name() + "\n");
            writer.write("# Type: " + signal.signalType() + "\n");
            writer.write("# Source: " + signal.sourceType() + "\n");
            writer.write(String.format(Locale.ROOT, "# Sample Rate: %.2f Hz\n", signal.sampleRate()));
            writer.write(String.format(Locale.ROOT, "# Duration: %.4f s\n", signal.duration()));
            writer.write("# Samples: " + signal.length() + "\n");
            writer.write("# Unit: " + signal.unit() + "\n");
            writer.write("# Created: " + signal.creationTime() + "\n");
            writer.write("time,value\n");

            int len = signal.length();
            double rate = signal.sampleRate();
            for (int i = 0; i < len; i++) {
                double t = i / rate;
                double val = signal.sampleAt(i);
                writer.write(String.format(Locale.ROOT, "%.6f,%.6f\n", t, val));
            }
        }
    }

    /**
     * Reads a CSV file and converts it into numerical samples and sample rate.
     *
     * @param file         source CSV file
     * @param fallbackRate sample rate to use if time column is not present
     * @return parsed CsvSignalData
     * @throws IOException if reading fails or file content is invalid
     */
    public static CsvSignalData readFromCsv(File file, double fallbackRate) throws IOException {
        if (file == null || !file.exists() || !file.isFile()) {
            throw new IOException("CSV file does not exist or is not a regular file.");
        }

        List<Double> timeList = new ArrayList<>();
        List<Double> valueList = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            String line;
            int lineNum = 0;
            boolean hasTimeCol = false;

            while ((line = reader.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) {
                    continue; // Skip comments and empty lines
                }

                // Split by comma, semicolon, or tab
                String[] tokens = line.split("[,;\\t]+");
                if (tokens.length == 0) continue;

                // Test if first non-comment row is a header
                if (timeList.isEmpty() && valueList.isEmpty()) {
                    try {
                        Double.parseDouble(tokens[0].trim());
                    } catch (NumberFormatException ex) {
                        // Header row, safely skip
                        continue;
                    }
                }

                try {
                    if (tokens.length >= 2) {
                        double t = Double.parseDouble(tokens[0].trim());
                        double val = Double.parseDouble(tokens[1].trim());
                        timeList.add(t);
                        valueList.add(val);
                        hasTimeCol = true;
                    } else if (tokens.length == 1) {
                        double val = Double.parseDouble(tokens[0].trim());
                        valueList.add(val);
                    }
                } catch (NumberFormatException ex) {
                    // Skip corrupt row or log
                }
            }

            if (valueList.isEmpty()) {
                throw new IOException("CSV file contains no valid numeric sample rows.");
            }

            int n = valueList.size();
            double[] samples = new double[n];
            for (int i = 0; i < n; i++) {
                samples[i] = valueList.get(i);
            }

            double sampleRate = fallbackRate > 0 ? fallbackRate : 100.0;
            if (hasTimeCol && timeList.size() >= 2) {
                double tStart = timeList.get(0);
                double tEnd = timeList.get(timeList.size() - 1);
                double timeSpan = tEnd - tStart;
                if (timeSpan > 0) {
                    sampleRate = (timeList.size() - 1) / timeSpan;
                }
            }

            double duration = n / sampleRate;
            return new CsvSignalData(samples, sampleRate, n, duration);
        }
    }
}
