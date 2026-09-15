package ui.editor.signalTab.generators;

/**
 * Strategy interface for generating numerical samples for an artificial signal.
 */
public interface SignalGenerator {

    /**
     * Generates numerical waveform samples using the supplied configuration parameters.
     *
     * @param params configured signal parameters
     * @return generated numerical samples array
     * @throws Exception if generation fails or parameters are invalid
     */
    double[] generate(SignalParameters params) throws Exception;
}
