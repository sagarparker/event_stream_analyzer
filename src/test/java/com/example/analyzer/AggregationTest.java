package com.example.analyzer;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static com.example.analyzer.EventRecords.*;
import static org.junit.jupiter.api.Assertions.*;

class AggregationTest {
    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) { return (Map<String, Object>) value; }

    private static void sensor(SensorAggregator aggregator, String name, String... readings) {
        for (String reading : readings) aggregator.accept(new SensorReading(name, new BigDecimal(reading)));
    }

    @Test void allEmptyAggregatorsReturnEmptyObjects() {
        assertEquals(Map.of(), new SensorAggregator().result());
        assertEquals(Map.of(), new DeviceAggregator().result());
        assertEquals(Map.of(), new AccessAggregator().result());
    }

    @Test void computesEvenMedianAndPopulationDeviation() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "humidity", "40", "50");
        assertEquals(Map.of("count", 2, "minimum", new BigDecimal("40"), "maximum", new BigDecimal("50"),
                "median", new BigDecimal("45"), "average", new BigDecimal("45"), "std_dev", new BigDecimal("5")),
                aggregator.result().get("humidity"));
    }

    @Test void oddMedianSingletonAndSensorGroups() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "a", "9", "1", "2");
        sensor(aggregator, "b", "-7");
        assertEquals(new BigDecimal("2"), object(aggregator.result().get("a")).get("median"));
        assertEquals(new BigDecimal("4"), object(aggregator.result().get("a")).get("average"));
        assertEquals(new BigDecimal("0"), object(aggregator.result().get("b")).get("std_dev"));
        assertEquals(new BigDecimal("-7"), object(aggregator.result().get("b")).get("minimum"));
    }

    @Test void roundsEverySensorStatisticHalfUp() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "x", "-1.25", "2.35");
        var stats = object(aggregator.result().get("x"));
        assertEquals(new BigDecimal("-1.3"), stats.get("minimum"));
        assertEquals(new BigDecimal("2.4"), stats.get("maximum"));
        assertEquals(new BigDecimal("0.6"), stats.get("median"));
        assertEquals(new BigDecimal("0.6"), stats.get("average"));
        assertEquals(new BigDecimal("1.8"), stats.get("std_dev"));
    }

    @Test void varianceSurvivesLargeOffsetAndResultsDoNotChangeOnRepeatedRead() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "x", "100000000000000000001", "100000000000000000003");
        assertEquals(new BigDecimal("1"), object(aggregator.result().get("x")).get("std_dev"));
        assertEquals(aggregator.result(), aggregator.result());
    }

    @Test void averagesRoundOnceWithoutLosingLargeIntegerOrFractionalDigits() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "p", "100000000000000000000000000000000",
                "100000000000000000000000000000000.5");
        sensor(aggregator, "q", "1234567890123456789012345678901234567.89");
        sensor(aggregator, "negative", "-100000000000000000000000000000000",
                "-100000000000000000000000000000000.5");
        assertEquals(new BigDecimal("100000000000000000000000000000000.3"),
                object(aggregator.result().get("p")).get("average"));
        assertEquals(new BigDecimal("1234567890123456789012345678901234567.9"),
                object(aggregator.result().get("q")).get("average"));
        assertEquals(new BigDecimal("-100000000000000000000000000000000.3"),
                object(aggregator.result().get("negative")).get("average"));
    }

    @Test void standardDeviationPreservesLargeIntegerAndFractionalDigits() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "x", "0", "2469135780246913578024691357802469135.78");
        assertEquals(new BigDecimal("1234567890123456789012345678901234567.9"),
                object(aggregator.result().get("x")).get("std_dev"));
    }

    @Test void exactDeviationAndAverageRoundingDistinguishesAdjacentHalfBoundaries() {
        var aggregator = new SensorAggregator();
        sensor(aggregator, "tie", "0", "0.1");
        sensor(aggregator, "below", "0", "0.09999999999999999999999999999999999999999");
        sensor(aggregator, "above", "0", "0.10000000000000000000000000000000000000001");
        sensor(aggregator, "thirds", "0", "0", "1");
        for (String statistic : List.of("average", "std_dev")) {
            assertEquals(new BigDecimal("0.1"), object(aggregator.result().get("tie")).get(statistic));
            assertEquals(BigDecimal.ZERO, object(aggregator.result().get("below")).get(statistic));
            assertEquals(new BigDecimal("0.1"), object(aggregator.result().get("above")).get(statistic));
        }
        assertEquals(new BigDecimal("0.5"), object(aggregator.result().get("thirds")).get("std_dev"));
    }

    @Test void deviceCountsAndSeverityTies() {
        var aggregator = new DeviceAggregator();
        for (var severity : Severity.values()) aggregator.accept(new DeviceEvent("all-tied", severity));
        aggregator.accept(new DeviceEvent("other", Severity.INFO));
        aggregator.accept(new DeviceEvent("other", Severity.INFO));
        aggregator.accept(new DeviceEvent("other", Severity.ERROR));
        var result = aggregator.result();
        assertEquals(3L, object(result.get("by_severity")).get("INFO"));
        var devices = object(result.get("by_device"));
        assertEquals(Map.of("total", 4L, "most_frequent_severity", "CRITICAL"), devices.get("all-tied"));
        assertEquals(Map.of("total", 3L, "most_frequent_severity", "INFO"), devices.get("other"));
    }

    @Test void tiesUseHighestSeverityThatActuallyAppears() {
        var aggregator = new DeviceAggregator();
        aggregator.accept(new DeviceEvent("d", Severity.INFO));
        aggregator.accept(new DeviceEvent("d", Severity.WARN));
        assertEquals("WARN", object(object(aggregator.result().get("by_device")).get("d"))
                .get("most_frequent_severity"));
        assertEquals(0L, object(aggregator.result().get("by_severity")).get("CRITICAL"));
    }

    @Test void nearestRankUsesLowerMiddleAndCeiling() {
        var aggregator = new AccessAggregator();
        for (int i = 10; i >= 1; i--) aggregator.accept(new AccessRecord("u", "d", AccessResult.GRANTED,
                BigInteger.valueOf(i)));
        assertEquals(Map.of("min", BigInteger.ONE, "max", BigInteger.TEN,
                "50_percentile", BigInteger.valueOf(5), "90_percentile", BigInteger.valueOf(9),
                "99_percentile", BigInteger.TEN), object(aggregator.result().get("d")).get("decision_times"));
    }

    @Test void flagsOnlyThreeDenialsOnSameDoorAndSortsUsers() {
        var aggregator = new AccessAggregator();
        for (int i = 0; i < 3; i++) {
            aggregator.accept(new AccessRecord("z", "a", AccessResult.DENIED, BigInteger.TEN));
            aggregator.accept(new AccessRecord("a", "a", AccessResult.DENIED, BigInteger.TEN));
        }
        for (int i = 0; i < 2; i++) aggregator.accept(new AccessRecord("split", "a", AccessResult.DENIED, BigInteger.ONE));
        aggregator.accept(new AccessRecord("split", "b", AccessResult.DENIED, BigInteger.ONE));
        aggregator.accept(new AccessRecord("split", "a", AccessResult.GRANTED, BigInteger.ONE));
        assertEquals(List.of("a", "z"), object(aggregator.result().get("a")).get("flagged_users"));
        assertEquals(List.of(), object(aggregator.result().get("b")).get("flagged_users"));
        assertEquals(Map.of("GRANTED", 1L, "DENIED", 8L), object(aggregator.result().get("a")).get("results"));
    }

    @Test void singletonAccessIncludesZeroCountAndAllPercentiles() {
        var aggregator = new AccessAggregator();
        aggregator.accept(new AccessRecord("u", "d", AccessResult.GRANTED, BigInteger.valueOf(12)));
        var stats = object(aggregator.result().get("d"));
        assertTrue(object(stats.get("decision_times")).values().stream().allMatch(BigInteger.valueOf(12)::equals));
        assertEquals(Map.of("GRANTED", 1L, "DENIED", 0L), stats.get("results"));
    }
}
