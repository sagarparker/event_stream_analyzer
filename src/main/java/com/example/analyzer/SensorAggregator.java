package com.example.analyzer;

import java.math.BigDecimal;
import java.math.BigInteger;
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
        var varianceNumerator = n.multiply(squares).subtract(sum.multiply(sum));
        return Map.of("count", size, "minimum", rounded(sorted.get(0)), "median", rounded(median),
                "average", rounded(sum.divide(n, 1, RoundingMode.HALF_UP)),
                "maximum", rounded(sorted.get(size - 1)),
                "std_dev", standardDeviation(varianceNumerator, BigInteger.valueOf(size).pow(2)));
    }

    private BigDecimal standardDeviation(BigDecimal numerator, BigInteger denominator) {
        // sqrt(variance * 100) is the deviation in tenths. Keep it as an exact fraction.
        var scaled = numerator.movePointRight(2);
        var dividend = scaled.unscaledValue();
        if (scaled.scale() >= 0) {
            denominator = denominator.multiply(BigInteger.TEN.pow(scaled.scale()));
        } else {
            dividend = dividend.multiply(BigInteger.TEN.pow(-scaled.scale()));
        }
        var tenths = dividend.divide(denominator).sqrt();
        // Round up exactly when sqrt(dividend / denominator) >= tenths + 1/2.
        var doubledMidpoint = tenths.shiftLeft(1).add(BigInteger.ONE);
        if (dividend.shiftLeft(2).compareTo(denominator.multiply(doubledMidpoint.pow(2))) >= 0) {
            tenths = tenths.add(BigInteger.ONE);
        }
        return rounded(new BigDecimal(tenths, 1));
    }

    private BigDecimal rounded(BigDecimal value) {
        var rounded = value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.scale() < 0 ? rounded.setScale(0) : rounded;
    }
}
