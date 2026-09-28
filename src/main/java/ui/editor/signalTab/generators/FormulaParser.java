package ui.editor.signalTab.generators;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * High-performance, zero-dependency mathematical expression parser and AST compiler.
 *
 * <p>Supports:
 * <ul>
 *   <li>Variables: {@code t} (time), {@code A} (amplitude), {@code f} (frequency),
 *       {@code phase} (phase in rad), {@code offset} (DC offset)</li>
 *   <li>Constants: {@code pi}, {@code e}</li>
 *   <li>Functions: {@code sin, cos, tan, asin, acos, atan, sinh, cosh, tanh,
 *       sqrt, cbrt, exp, log, ln, log10, abs, floor, ceil, round}</li>
 *   <li>Operators: {@code +, -, *, /, ^ (power), % (modulo)}, unary {@code +, -}, parentheses</li>
 * </ul>
 */
public final class FormulaParser {

    @FunctionalInterface
    public interface CompiledFormula {
        double evaluate(double t, double A, double f, double phase, double offset);
    }

    private FormulaParser() {
    }

    /**
     * Validates a mathematical expression without throwing an uncaught exception.
     *
     * @param expression the formula text
     * @return null if valid, or an error message describing the syntax issue
     */
    public static String validate(String expression) {
        if (expression == null || expression.isBlank()) {
            return "Expression cannot be empty.";
        }
        if (ui.editor.signalTab.nativebridge.NativeSignalBridge.isAvailable()) {
            return ui.editor.signalTab.nativebridge.NativeSignalBridge.validateFormula(expression);
        }
        try {
            CompiledFormula compiled = parse(expression);
            // Test evaluation with sample numbers
            double result = compiled.evaluate(0.0, 1.0, 1.0, 0.0, 0.0);
            if (Double.isNaN(result)) {
                return "Expression evaluated to NaN at t = 0.";
            }
            return null;
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    /**
     * Parses and compiles a formula into an executable AST.
     *
     * @param expression the formula text
     * @return compiled formula instance
     * @throws IllegalArgumentException if the expression syntax is invalid
     */
    public static CompiledFormula parse(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("Formula expression is empty.");
        }
        List<Token> tokens = tokenize(expression);
        Parser parser = new Parser(tokens);
        CompiledFormula root = parser.parseExpression();
        if (parser.hasMore()) {
            throw new IllegalArgumentException("Unexpected token after expression: " + parser.peek().text);
        }
        return root;
    }

    // =========================================================================
    // Tokenizer
    // =========================================================================

    private enum TokenType {
        NUMBER, IDENTIFIER, PLUS, MINUS, MULTIPLY, DIVIDE, POWER, MODULO, LPAREN, RPAREN, COMMA
    }

    private static class Token {
        final TokenType type;
        final String text;
        final double numberValue;

        Token(TokenType type, String text) {
            this(type, text, 0.0);
        }

        Token(TokenType type, String text, double numberValue) {
            this.type = type;
            this.text = text;
            this.numberValue = numberValue;
        }
    }

    private static List<Token> tokenize(String input) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int len = input.length();

        while (i < len) {
            char c = input.charAt(i);

            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            if (Character.isDigit(c) || (c == '.' && i + 1 < len && Character.isDigit(input.charAt(i + 1)))) {
                int start = i;
                boolean seenDot = false;
                while (i < len && (Character.isDigit(input.charAt(i)) || (!seenDot && input.charAt(i) == '.'))) {
                    if (input.charAt(i) == '.') seenDot = true;
                    i++;
                }
                // Check for scientific notation (e.g. 1e-3, 2.5E4)
                if (i < len && (input.charAt(i) == 'e' || input.charAt(i) == 'E')) {
                    int eIdx = i;
                    i++;
                    if (i < len && (input.charAt(i) == '+' || input.charAt(i) == '-')) {
                        i++;
                    }
                    if (i < len && Character.isDigit(input.charAt(i))) {
                        while (i < len && Character.isDigit(input.charAt(i))) {
                            i++;
                        }
                    } else {
                        i = eIdx; // back off
                    }
                }
                String numStr = input.substring(start, i);
                double val;
                try {
                    val = Double.parseDouble(numStr);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid number format: " + numStr);
                }
                tokens.add(new Token(TokenType.NUMBER, numStr, val));
                continue;
            }

            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < len && (Character.isLetterOrDigit(input.charAt(i)) || input.charAt(i) == '_')) {
                    i++;
                }
                String id = input.substring(start, i);
                tokens.add(new Token(TokenType.IDENTIFIER, id));
                continue;
            }

            switch (c) {
                case '+' -> tokens.add(new Token(TokenType.PLUS, "+"));
                case '-' -> tokens.add(new Token(TokenType.MINUS, "-"));
                case '*' -> tokens.add(new Token(TokenType.MULTIPLY, "*"));
                case '/' -> tokens.add(new Token(TokenType.DIVIDE, "/"));
                case '^' -> tokens.add(new Token(TokenType.POWER, "^"));
                case '%' -> tokens.add(new Token(TokenType.MODULO, "%"));
                case '(' -> tokens.add(new Token(TokenType.LPAREN, "("));
                case ')' -> tokens.add(new Token(TokenType.RPAREN, ")"));
                case ',' -> tokens.add(new Token(TokenType.COMMA, ","));
                default -> throw new IllegalArgumentException("Unsupported character in formula: '" + c + "'");
            }
            i++;
        }

        return tokens;
    }

    // =========================================================================
    // Recursive Descent Parser
    // =========================================================================

    private static class Parser {
        private final List<Token> tokens;
        private int pos = 0;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        boolean hasMore() {
            return pos < tokens.size();
        }

        Token peek() {
            return pos < tokens.size() ? tokens.get(pos) : null;
        }

        Token consume() {
            return pos < tokens.size() ? tokens.get(pos++) : null;
        }

        boolean match(TokenType type) {
            if (pos < tokens.size() && tokens.get(pos).type == type) {
                pos++;
                return true;
            }
            return false;
        }

        CompiledFormula parseExpression() {
            return parseAddSub();
        }

        private CompiledFormula parseAddSub() {
            CompiledFormula node = parseMulDiv();
            while (hasMore()) {
                if (match(TokenType.PLUS)) {
                    CompiledFormula right = parseMulDiv();
                    CompiledFormula left = node;
                    node = (t, A, f, phase, offset) -> left.evaluate(t, A, f, phase, offset) + right.evaluate(t, A, f, phase, offset);
                } else if (match(TokenType.MINUS)) {
                    CompiledFormula right = parseMulDiv();
                    CompiledFormula left = node;
                    node = (t, A, f, phase, offset) -> left.evaluate(t, A, f, phase, offset) - right.evaluate(t, A, f, phase, offset);
                } else {
                    break;
                }
            }
            return node;
        }

        private CompiledFormula parseMulDiv() {
            CompiledFormula node = parsePower();
            while (hasMore()) {
                if (match(TokenType.MULTIPLY)) {
                    CompiledFormula right = parsePower();
                    CompiledFormula left = node;
                    node = (t, A, f, phase, offset) -> left.evaluate(t, A, f, phase, offset) * right.evaluate(t, A, f, phase, offset);
                } else if (match(TokenType.DIVIDE)) {
                    CompiledFormula right = parsePower();
                    CompiledFormula left = node;
                    node = (t, A, f, phase, offset) -> {
                        double denom = right.evaluate(t, A, f, phase, offset);
                        return denom == 0.0 ? 0.0 : left.evaluate(t, A, f, phase, offset) / denom;
                    };
                } else if (match(TokenType.MODULO)) {
                    CompiledFormula right = parsePower();
                    CompiledFormula left = node;
                    node = (t, A, f, phase, offset) -> left.evaluate(t, A, f, phase, offset) % right.evaluate(t, A, f, phase, offset);
                } else {
                    break;
                }
            }
            return node;
        }

        private CompiledFormula parsePower() {
            CompiledFormula node = parseUnary();
            if (match(TokenType.POWER)) {
                CompiledFormula right = parsePower(); // right-associative: 2^3^4 = 2^(3^4)
                CompiledFormula left = node;
                node = (t, A, f, phase, offset) -> Math.pow(left.evaluate(t, A, f, phase, offset), right.evaluate(t, A, f, phase, offset));
            }
            return node;
        }

        private CompiledFormula parseUnary() {
            if (match(TokenType.PLUS)) {
                return parseUnary();
            }
            if (match(TokenType.MINUS)) {
                CompiledFormula inner = parseUnary();
                return (t, A, f, phase, offset) -> -inner.evaluate(t, A, f, phase, offset);
            }
            return parsePrimary();
        }

        private CompiledFormula parsePrimary() {
            Token tok = consume();
            if (tok == null) {
                throw new IllegalArgumentException("Unexpected end of expression.");
            }

            if (tok.type == TokenType.NUMBER) {
                double val = tok.numberValue;
                return (t, A, f, phase, offset) -> val;
            }

            if (tok.type == TokenType.LPAREN) {
                CompiledFormula inner = parseExpression();
                if (!match(TokenType.RPAREN)) {
                    throw new IllegalArgumentException("Missing closing parenthesis ')'");
                }
                return inner;
            }

            if (tok.type == TokenType.IDENTIFIER) {
                String id = tok.text.toLowerCase(Locale.ROOT);

                // Check for function call
                if (peek() != null && peek().type == TokenType.LPAREN) {
                    consume(); // eat '('
                    CompiledFormula arg1 = parseExpression();
                    CompiledFormula arg2 = null;
                    if (match(TokenType.COMMA)) {
                        arg2 = parseExpression();
                    }
                    if (!match(TokenType.RPAREN)) {
                        throw new IllegalArgumentException("Missing closing parenthesis ')' in function call '" + id + "'");
                    }
                    return buildFunction(id, arg1, arg2);
                }

                // Check variables & constants
                return switch (id) {
                    case "t", "time" -> (t, A, f, phase, offset) -> t;
                    case "a", "amp", "amplitude" -> (t, A, f, phase, offset) -> A;
                    case "f", "freq", "frequency" -> (t, A, f, phase, offset) -> f;
                    case "phase", "phi" -> (t, A, f, phase, offset) -> phase;
                    case "offset", "dc" -> (t, A, f, phase, offset) -> offset;
                    case "pi" -> (t, A, f, phase, offset) -> Math.PI;
                    case "e" -> (t, A, f, phase, offset) -> Math.E;
                    default -> throw new IllegalArgumentException("Unknown variable or symbol: '" + tok.text + "'");
                };
            }

            throw new IllegalArgumentException("Unexpected token: '" + tok.text + "'");
        }

        private CompiledFormula buildFunction(String name, CompiledFormula arg1, CompiledFormula arg2) {
            return switch (name) {
                case "sin" -> (t, A, f, phase, offset) -> Math.sin(arg1.evaluate(t, A, f, phase, offset));
                case "cos" -> (t, A, f, phase, offset) -> Math.cos(arg1.evaluate(t, A, f, phase, offset));
                case "tan" -> (t, A, f, phase, offset) -> Math.tan(arg1.evaluate(t, A, f, phase, offset));
                case "asin" -> (t, A, f, phase, offset) -> Math.asin(arg1.evaluate(t, A, f, phase, offset));
                case "acos" -> (t, A, f, phase, offset) -> Math.acos(arg1.evaluate(t, A, f, phase, offset));
                case "atan" -> (t, A, f, phase, offset) -> Math.atan(arg1.evaluate(t, A, f, phase, offset));
                case "sinh" -> (t, A, f, phase, offset) -> Math.sinh(arg1.evaluate(t, A, f, phase, offset));
                case "cosh" -> (t, A, f, phase, offset) -> Math.cosh(arg1.evaluate(t, A, f, phase, offset));
                case "tanh" -> (t, A, f, phase, offset) -> Math.tanh(arg1.evaluate(t, A, f, phase, offset));
                case "sqrt" -> (t, A, f, phase, offset) -> {
                    double val = arg1.evaluate(t, A, f, phase, offset);
                    return val < 0 ? 0.0 : Math.sqrt(val);
                };
                case "cbrt" -> (t, A, f, phase, offset) -> Math.cbrt(arg1.evaluate(t, A, f, phase, offset));
                case "exp" -> (t, A, f, phase, offset) -> Math.exp(arg1.evaluate(t, A, f, phase, offset));
                case "log", "ln" -> (t, A, f, phase, offset) -> {
                    double val = arg1.evaluate(t, A, f, phase, offset);
                    return val <= 0 ? 0.0 : Math.log(val);
                };
                case "log10" -> (t, A, f, phase, offset) -> {
                    double val = arg1.evaluate(t, A, f, phase, offset);
                    return val <= 0 ? 0.0 : Math.log10(val);
                };
                case "abs" -> (t, A, f, phase, offset) -> Math.abs(arg1.evaluate(t, A, f, phase, offset));
                case "floor" -> (t, A, f, phase, offset) -> Math.floor(arg1.evaluate(t, A, f, phase, offset));
                case "ceil" -> (t, A, f, phase, offset) -> Math.ceil(arg1.evaluate(t, A, f, phase, offset));
                case "round" -> (t, A, f, phase, offset) -> Math.round(arg1.evaluate(t, A, f, phase, offset));
                case "pow" -> {
                    if (arg2 == null) throw new IllegalArgumentException("pow(x, y) requires two arguments.");
                    CompiledFormula finalArg = arg2;
                    yield (t, A, f, phase, offset) -> Math.pow(arg1.evaluate(t, A, f, phase, offset), finalArg.evaluate(t, A, f, phase, offset));
                }
                case "atan2" -> {
                    if (arg2 == null) throw new IllegalArgumentException("atan2(y, x) requires two arguments.");
                    CompiledFormula finalArg = arg2;
                    yield (t, A, f, phase, offset) -> Math.atan2(arg1.evaluate(t, A, f, phase, offset), finalArg.evaluate(t, A, f, phase, offset));
                }
                default -> throw new IllegalArgumentException("Unsupported function: '" + name + "'");
            };
        }
    }
}
