package com.example.analyzer;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import static com.example.analyzer.EventRecords.SensorReading;

public final class SensorAggregator implements Aggregator<SensorReading> {
    private final Map<String, List<BigDecimal>> readings = new TreeMap<>();

    @Override
    public void accept(SensorReading record) {
        readings.computeIfAbsent(record.sensor(), key -> new ArrayList<>()).add(record.reading());
    }

    @Override
    public Map<String, Object> result() {
        var result = new TreeMap<String, Object>();
        readings.forEach((sensor, values) -> result.put(sensor, statistics(values)));
        return result;
    }

    private Map<String, Object> statistics(List<BigDecimal> values) {
        var sorted = values.stream().sorted().toList();
        int size = sorted.size();
        var n = BigDecimal.valueOf(size);
        var sum = BigDecimal.ZERO;
        var squares = BigDecimal.ZERO;
        for (var value : sorted) {
            sum = sum.add(value);
            squares = squares.add(value.multiply(value));
        }
        var median = size % 2 == 1 ? sorted.get(size / 2)
                : sorted.get(size / 2 - 1).add(sorted.get(size / 2)).divide(BigDecimal.valueOf(2));
        // Keep the numerator exact so a large offset cannot cancel out a small variance.
        var variance = n.multiply(squares).subtract(sum.multiply(sum))
                .divide(n.multiply(n), MathContext.DECIMAL128);
        return Map.of("count", size, "minimum", rounded(sorted.get(0)), "median", rounded(median),
                "average", rounded(sum.divide(n, MathContext.DECIMAL128)),
                "maximum", rounded(sorted.get(size - 1)),
                "std_dev", rounded(variance.sqrt(MathContext.DECIMAL128)));
    }

    private BigDecimal rounded(BigDecimal value) {
        var rounded = value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.scale() < 0 ? rounded.setScale(0) : rounded;
    }
}
