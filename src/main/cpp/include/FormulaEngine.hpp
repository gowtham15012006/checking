#ifndef ASTRA_FORMULA_ENGINE_HPP
#define ASTRA_FORMULA_ENGINE_HPP

#include <string>
#include <memory>
#include <vector>

namespace Astra {

class FormulaNode {
public:
    virtual ~FormulaNode() = default;
    virtual double evaluate(double t, double A, double f, double phase, double offset) const = 0;
};

class FormulaEngine {
public:
    static std::shared_ptr<FormulaNode> parse(const std::string& expression);
    static bool validate(const std::string& expression, std::string& outError);
    static void evaluateBatch(const FormulaNode& node, double* samples, int count, double sampleRate, double A, double f, double phaseRad, double offset, bool additive);
};

} // namespace Astra

#endif // ASTRA_FORMULA_ENGINE_HPP
