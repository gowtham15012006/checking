package ui.editor.signalTab.generators;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class FormulaParserTest {

    @Test
    public void testBasicArithmetic() {
        FormulaParser.CompiledFormula f = FormulaParser.parse("2 + 3 * 4");
        assertEquals(14.0, f.evaluate(0, 0, 0, 0, 0), 1e-9);

        FormulaParser.CompiledFormula f2 = FormulaParser.parse("(2 + 3) * 4");
        assertEquals(20.0, f2.evaluate(0, 0, 0, 0, 0), 1e-9);

        FormulaParser.CompiledFormula f3 = FormulaParser.parse("2 ^ 3");
        assertEquals(8.0, f3.evaluate(0, 0, 0, 0, 0), 1e-9);
    }

    @Test
    public void testVariablesAndConstants() {
        FormulaParser.CompiledFormula f = FormulaParser.parse("A * sin(2 * pi * f * t) + offset");
        // t = 0 -> A * sin(0) + offset = offset
        assertEquals(5.0, f.evaluate(0.0, 2.0, 1.0, 0.0, 5.0), 1e-9);

        // t = 0.25, f = 1.0 -> 2 * pi * 1.0 * 0.25 = pi/2 -> sin(pi/2) = 1.0
        // -> 2.0 * 1.0 + 5.0 = 7.0
        assertEquals(7.0, f.evaluate(0.25, 2.0, 1.0, 0.0, 5.0), 1e-6);
    }

    @Test
    public void testMathFunctions() {
        FormulaParser.CompiledFormula fCos = FormulaParser.parse("cos(0)");
        assertEquals(1.0, fCos.evaluate(0, 0, 0, 0, 0), 1e-9);

        FormulaParser.CompiledFormula fSqrt = FormulaParser.parse("sqrt(16)");
        assertEquals(4.0, fSqrt.evaluate(0, 0, 0, 0, 0), 1e-9);

        FormulaParser.CompiledFormula fExp = FormulaParser.parse("exp(0)");
        assertEquals(1.0, fExp.evaluate(0, 0, 0, 0, 0), 1e-9);

        FormulaParser.CompiledFormula fAbs = FormulaParser.parse("abs(-4.5)");
        assertEquals(4.5, fAbs.evaluate(0, 0, 0, 0, 0), 1e-9);
    }

    @Test
    public void testCustomFormulaGenerator() throws Exception {
        SignalParameters params = new SignalParameters();
        params.setSignalType(SignalType.STEP);
        params.setCustomOption(CustomOption.REPLACE);
        params.setFormula("A * sin(2 * pi * f * t) + 0.5 * cos(4 * pi * f * t)");
        params.setAmplitude(2.0);
        params.setFrequency(1.0);
        params.setSampleRate(100.0);
        params.setDuration(1.0);

        ArtificialSignalGenerator.GeneratedSignalResult result = ArtificialSignalGenerator.generate(params);
        assertEquals(100, result.samples().length);
        // t = 0: 2*sin(0) + 0.5*cos(0) = 0.5
        assertEquals(0.5, result.samples()[0], 1e-6);
    }

    @Test
    public void testValidationAndErrors() {
        assertNotNull(FormulaParser.validate(""));
        assertNotNull(FormulaParser.validate("sin(2 * pi")); // unclosed parenthesis
        assertNotNull(FormulaParser.validate("2 + unknownVar")); // unknown variable
        assertNull(FormulaParser.validate("A * sin(2 * pi * f * t) + offset")); // valid
    }
}
