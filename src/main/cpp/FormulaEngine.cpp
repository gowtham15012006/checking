#if __has_include("../include/FormulaEngine.hpp")
#include "../include/FormulaEngine.hpp"
#else
#include "FormulaEngine.hpp"
#endif
#include <cmath>
#include <cctype>
#include <stdexcept>
#include <algorithm>

namespace Astra {

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif
#ifndef M_E
#define M_E 2.71828182845904523536
#endif

enum class TokenType {
    NUMBER, IDENTIFIER, PLUS, MINUS, MULTIPLY, DIVIDE, POWER, MODULO, LPAREN, RPAREN, COMMA
};

struct Token {
    TokenType type;
    std::string text;
    double numberValue = 0.0;
};

// AST Nodes
class NumberNode : public FormulaNode {
    double val_;
public:
    explicit NumberNode(double val) : val_(val) {}
    double evaluate(double, double, double, double, double) const override { return val_; }
};

enum class VarType { T, A, F, PHASE, OFFSET, PI_CONST, E_CONST };

class VariableNode : public FormulaNode {
    VarType var_;
public:
    explicit VariableNode(VarType var) : var_(var) {}
    double evaluate(double t, double A, double f, double phase, double offset) const override {
        switch (var_) {
            case VarType::T: return t;
            case VarType::A: return A;
            case VarType::F: return f;
            case VarType::PHASE: return phase;
            case VarType::OFFSET: return offset;
            case VarType::PI_CONST: return M_PI;
            case VarType::E_CONST: return M_E;
        }
        return 0.0;
    }
};

class BinaryOpNode : public FormulaNode {
    std::shared_ptr<FormulaNode> left_;
    std::shared_ptr<FormulaNode> right_;
    TokenType op_;
public:
    BinaryOpNode(TokenType op, std::shared_ptr<FormulaNode> left, std::shared_ptr<FormulaNode> right)
        : op_(op), left_(std::move(left)), right_(std::move(right)) {}

    double evaluate(double t, double A, double f, double phase, double offset) const override {
        double l = left_->evaluate(t, A, f, phase, offset);
        double r = right_->evaluate(t, A, f, phase, offset);
        switch (op_) {
            case TokenType::PLUS: return l + r;
            case TokenType::MINUS: return l - r;
            case TokenType::MULTIPLY: return l * r;
            case TokenType::DIVIDE: return (r == 0.0) ? 0.0 : (l / r);
            case TokenType::MODULO: return std::fmod(l, r);
            case TokenType::POWER: return std::pow(l, r);
            default: return 0.0;
        }
    }
};

class UnaryMinusNode : public FormulaNode {
    std::shared_ptr<FormulaNode> inner_;
public:
    explicit UnaryMinusNode(std::shared_ptr<FormulaNode> inner) : inner_(std::move(inner)) {}
    double evaluate(double t, double A, double f, double phase, double offset) const override {
        return -inner_->evaluate(t, A, f, phase, offset);
    }
};

class FunctionNode : public FormulaNode {
    std::string name_;
    std::shared_ptr<FormulaNode> arg1_;
    std::shared_ptr<FormulaNode> arg2_;
public:
    FunctionNode(std::string name, std::shared_ptr<FormulaNode> arg1, std::shared_ptr<FormulaNode> arg2 = nullptr)
        : name_(std::move(name)), arg1_(std::move(arg1)), arg2_(std::move(arg2)) {}

    double evaluate(double t, double A, double f, double phase, double offset) const override {
        double v1 = arg1_->evaluate(t, A, f, phase, offset);
        if (name_ == "sin") return std::sin(v1);
        if (name_ == "cos") return std::cos(v1);
        if (name_ == "tan") return std::tan(v1);
        if (name_ == "asin") return std::asin(v1);
        if (name_ == "acos") return std::acos(v1);
        if (name_ == "atan") return std::atan(v1);
        if (name_ == "sinh") return std::sinh(v1);
        if (name_ == "cosh") return std::cosh(v1);
        if (name_ == "tanh") return std::tanh(v1);
        if (name_ == "sqrt") return v1 < 0.0 ? 0.0 : std::sqrt(v1);
        if (name_ == "cbrt") return std::cbrt(v1);
        if (name_ == "exp") return std::exp(v1);
        if (name_ == "log" || name_ == "ln") return v1 <= 0.0 ? 0.0 : std::log(v1);
        if (name_ == "log10") return v1 <= 0.0 ? 0.0 : std::log10(v1);
        if (name_ == "abs") return std::abs(v1);
        if (name_ == "floor") return std::floor(v1);
        if (name_ == "ceil") return std::ceil(v1);
        if (name_ == "round") return std::round(v1);
        if (name_ == "pow") {
            double v2 = arg2_ ? arg2_->evaluate(t, A, f, phase, offset) : 1.0;
            return std::pow(v1, v2);
        }
        if (name_ == "atan2") {
            double v2 = arg2_ ? arg2_->evaluate(t, A, f, phase, offset) : 0.0;
            return std::atan2(v1, v2);
        }
        return 0.0;
    }
};

static std::vector<Token> tokenize(const std::string& input) {
    std::vector<Token> tokens;
    size_t i = 0;
    size_t len = input.length();

    while (i < len) {
        char c = input[i];
        if (std::isspace(static_cast<unsigned char>(c))) {
            i++;
            continue;
        }

        if (std::isdigit(static_cast<unsigned char>(c)) || (c == '.' && i + 1 < len && std::isdigit(static_cast<unsigned char>(input[i + 1])))) {
            size_t start = i;
            bool seenDot = false;
            while (i < len && (std::isdigit(static_cast<unsigned char>(input[i])) || (!seenDot && input[i] == '.'))) {
                if (input[i] == '.') seenDot = true;
                i++;
            }
            if (i < len && (input[i] == 'e' || input[i] == 'E')) {
                size_t eIdx = i++;
                if (i < len && (input[i] == '+' || input[i] == '-')) {
                    i++;
                }
                if (i < len && std::isdigit(static_cast<unsigned char>(input[i]))) {
                    while (i < len && std::isdigit(static_cast<unsigned char>(input[i]))) i++;
                } else {
                    i = eIdx;
                }
            }
            std::string numStr = input.substr(start, i - start);
            double val = std::stod(numStr);
            tokens.push_back({TokenType::NUMBER, numStr, val});
            continue;
        }

        if (std::isalpha(static_cast<unsigned char>(c)) || c == '_') {
            size_t start = i;
            while (i < len && (std::isalnum(static_cast<unsigned char>(input[i])) || input[i] == '_')) {
                i++;
            }
            std::string id = input.substr(start, i - start);
            tokens.push_back({TokenType::IDENTIFIER, id, 0.0});
            continue;
        }

        switch (c) {
            case '+': tokens.push_back({TokenType::PLUS, "+", 0.0}); break;
            case '-': tokens.push_back({TokenType::MINUS, "-", 0.0}); break;
            case '*': tokens.push_back({TokenType::MULTIPLY, "*", 0.0}); break;
            case '/': tokens.push_back({TokenType::DIVIDE, "/", 0.0}); break;
            case '^': tokens.push_back({TokenType::POWER, "^", 0.0}); break;
            case '%': tokens.push_back({TokenType::MODULO, "%", 0.0}); break;
            case '(': tokens.push_back({TokenType::LPAREN, "(", 0.0}); break;
            case ')': tokens.push_back({TokenType::RPAREN, ")", 0.0}); break;
            case ',': tokens.push_back({TokenType::COMMA, ",", 0.0}); break;
            default:
                throw std::runtime_error(std::string("Unsupported character in formula: '") + c + "'");
        }
        i++;
    }
    return tokens;
}

class FormulaParserImpl {
    std::vector<Token> tokens_;
    size_t pos_ = 0;

public:
    explicit FormulaParserImpl(std::vector<Token> tokens) : tokens_(std::move(tokens)) {}

    bool hasMore() const { return pos_ < tokens_.size(); }
    const Token* peek() const { return pos_ < tokens_.size() ? &tokens_[pos_] : nullptr; }
    Token consume() { return tokens_[pos_++]; }

    bool match(TokenType type) {
        if (pos_ < tokens_.size() && tokens_[pos_].type == type) {
            pos_++;
            return true;
        }
        return false;
    }

    std::shared_ptr<FormulaNode> parseExpression() {
        return parseAddSub();
    }

private:
    std::shared_ptr<FormulaNode> parseAddSub() {
        auto node = parseMulDiv();
        while (hasMore()) {
            if (match(TokenType::PLUS)) {
                auto right = parseMulDiv();
                node = std::make_shared<BinaryOpNode>(TokenType::PLUS, node, right);
            } else if (match(TokenType::MINUS)) {
                auto right = parseMulDiv();
                node = std::make_shared<BinaryOpNode>(TokenType::MINUS, node, right);
            } else {
                break;
            }
        }
        return node;
    }

    std::shared_ptr<FormulaNode> parseMulDiv() {
        auto node = parsePower();
        while (hasMore()) {
            if (match(TokenType::MULTIPLY)) {
                auto right = parsePower();
                node = std::make_shared<BinaryOpNode>(TokenType::MULTIPLY, node, right);
            } else if (match(TokenType::DIVIDE)) {
                auto right = parsePower();
                node = std::make_shared<BinaryOpNode>(TokenType::DIVIDE, node, right);
            } else if (match(TokenType::MODULO)) {
                auto right = parsePower();
                node = std::make_shared<BinaryOpNode>(TokenType::MODULO, node, right);
            } else {
                break;
            }
        }
        return node;
    }

    std::shared_ptr<FormulaNode> parsePower() {
        auto node = parseUnary();
        if (match(TokenType::POWER)) {
            auto right = parsePower(); // right-associative
            node = std::make_shared<BinaryOpNode>(TokenType::POWER, node, right);
        }
        return node;
    }

    std::shared_ptr<FormulaNode> parseUnary() {
        if (match(TokenType::PLUS)) {
            return parseUnary();
        }
        if (match(TokenType::MINUS)) {
            auto inner = parseUnary();
            return std::make_shared<UnaryMinusNode>(inner);
        }
        return parsePrimary();
    }

    std::shared_ptr<FormulaNode> parsePrimary() {
        if (!hasMore()) {
            throw std::runtime_error("Unexpected end of expression.");
        }
        Token tok = consume();

        if (tok.type == TokenType::NUMBER) {
            return std::make_shared<NumberNode>(tok.numberValue);
        }

        if (tok.type == TokenType::LPAREN) {
            auto inner = parseExpression();
            if (!match(TokenType::RPAREN)) {
                throw std::runtime_error("Missing closing parenthesis ')'");
            }
            return inner;
        }

        if (tok.type == TokenType::IDENTIFIER) {
            std::string id = tok.text;
            std::transform(id.begin(), id.end(), id.begin(), [](unsigned char c) { return std::tolower(c); });

            // Function call
            if (peek() && peek()->type == TokenType::LPAREN) {
                consume(); // eat '('
                auto arg1 = parseExpression();
                std::shared_ptr<FormulaNode> arg2 = nullptr;
                if (match(TokenType::COMMA)) {
                    arg2 = parseExpression();
                }
                if (!match(TokenType::RPAREN)) {
                    throw std::runtime_error("Missing closing parenthesis ')' in function call '" + id + "'");
                }
                return buildFunction(id, arg1, arg2);
            }

            // Variables & Constants
            if (id == "t" || id == "time") return std::make_shared<VariableNode>(VarType::T);
            if (id == "a" || id == "amp" || id == "amplitude") return std::make_shared<VariableNode>(VarType::A);
            if (id == "f" || id == "freq" || id == "frequency") return std::make_shared<VariableNode>(VarType::F);
            if (id == "phase" || id == "phi") return std::make_shared<VariableNode>(VarType::PHASE);
            if (id == "offset" || id == "dc") return std::make_shared<VariableNode>(VarType::OFFSET);
            if (id == "pi") return std::make_shared<VariableNode>(VarType::PI_CONST);
            if (id == "e") return std::make_shared<VariableNode>(VarType::E_CONST);

            throw std::runtime_error("Unknown variable or symbol: '" + tok.text + "'");
        }

        throw std::runtime_error("Unexpected token: '" + tok.text + "'");
    }

    std::shared_ptr<FormulaNode> buildFunction(const std::string& name, std::shared_ptr<FormulaNode> arg1, std::shared_ptr<FormulaNode> arg2) {
        static const std::vector<std::string> validFuncs = {
            "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh",
            "sqrt", "cbrt", "exp", "log", "ln", "log10", "abs", "floor", "ceil", "round", "pow", "atan2"
        };
        if (std::find(validFuncs.begin(), validFuncs.end(), name) == validFuncs.end()) {
            throw std::runtime_error("Unsupported function: '" + name + "'");
        }
        if (name == "pow" && !arg2) throw std::runtime_error("pow(x, y) requires two arguments.");
        if (name == "atan2" && !arg2) throw std::runtime_error("atan2(y, x) requires two arguments.");

        return std::make_shared<FunctionNode>(name, arg1, arg2);
    }
};

std::shared_ptr<FormulaNode> FormulaEngine::parse(const std::string& expression) {
    if (expression.empty()) {
        throw std::runtime_error("Formula expression is empty.");
    }
    auto tokens = tokenize(expression);
    FormulaParserImpl parser(std::move(tokens));
    auto root = parser.parseExpression();
    if (parser.hasMore()) {
        throw std::runtime_error("Unexpected token after expression: " + parser.peek()->text);
    }
    return root;
}

bool FormulaEngine::validate(const std::string& expression, std::string& outError) {
    if (expression.empty()) {
        outError = "Expression cannot be empty.";
        return false;
    }
    try {
        auto node = parse(expression);
        double testVal = node->evaluate(0.0, 1.0, 1.0, 0.0, 0.0);
        if (std::isnan(testVal)) {
            outError = "Expression evaluated to NaN at t = 0.";
            return false;
        }
        return true;
    } catch (const std::exception& ex) {
        outError = ex.what();
        return false;
    }
}

void FormulaEngine::evaluateBatch(const FormulaNode& node, double* samples, int count, double sampleRate, double A, double f, double phaseRad, double offset, bool additive) {
    if (!samples || count <= 0) return;
    double rate = sampleRate > 0 ? sampleRate : 100.0;

    for (int i = 0; i < count; ++i) {
        double t = static_cast<double>(i) / rate;
        double val = node.evaluate(t, A, f, phaseRad, offset);
        if (additive) {
            samples[i] += val;
        } else {
            samples[i] = val;
        }
    }
}

} // namespace Astra
