#pragma once
#ifndef ASTRA_DSP_STATISTICS_HPP
#define ASTRA_DSP_STATISTICS_HPP

#include "AstraEngine.h"

namespace Astra {

class DspStatistics {
public:
    static SignalMetrics calculate(const double* samples, int count, double sampleRate);
};

} // namespace Astra

#endif // ASTRA_DSP_STATISTICS_HPP
