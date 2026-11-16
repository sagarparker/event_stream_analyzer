package com.example.analyzer;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static com.example.analyzer.EventRecords.*;

class ClassificationTest {
    @Test void acceptsArbitrarySensorNamesAndExponents() {
        var reading = Classifiers.sensor(Map.of("sensor", "custom", "reading", "-2.5e2", "extra", "ignored"))
                .orElseThrow();
        assertEquals("custom", reading.sensor());
        assertEquals(0, new BigDecimal("-250").compareTo(reading.reading()));
    }

    @ParameterizedTest @ValueSource(strings = {"abc", "NaN", "Infinity", "1_000", "", "1.2.3"})
    void rejectsInvalidReadings(String value) {
        assertTrue(Classifiers.sensor(Map.of("sensor", "x", "reading", value)).isEmpty());
    }

    @Test void requiresAllSensorFields() {
        assertTrue(Classifiers.sensor(Map.of("sensor", "x")).isEmpty());
        assertTrue(Classifiers.sensor(Map.of("reading", "1")).isEmpty());
        assertTrue(Classifiers.sensor(Map.of("sensor", " ", "reading", "1")).isEmpty());
    }

    @Test void deviceSeveritiesAreExactAndDeviceIsRequired() {
        for (var severity : Severity.values()) {
            assertEquals(severity, Classifiers.device(Map.of("device", "d", "severity", severity.name()))
                    .orElseThrow().severity());
        }
        assertTrue(Classifiers.device(Map.of("severity", "INFO")).isEmpty());
        assertTrue(Classifiers.device(Map.of("device", "d", "severity", "info")).isEmpty());
        assertTrue(Classifiers.device(Map.of("device", "d", "severity", "DEBUG")).isEmpty());
    }

    @Test void accessRequiresAllFourFields() {
        var valid = Map.of("user", "u", "door", "d", "result", "DENIED", "duration_ms", "12");
        for (String key : valid.keySet()) {
            var missing = new java.util.HashMap<>(valid);
            missing.remove(key);
            assertTrue(Classifiers.access(missing).isEmpty(), key);
        }
        assertEquals(AccessResult.DENIED, Classifiers.access(valid).orElseThrow().result());
    }

    @ParameterizedTest @ValueSource(strings = {"1.0", "1e2", "bad", "NaN", ""})
    void rejectsNonintegerDurations(String duration) {
        assertTrue(Classifiers.access(Map.of("user", "u", "door", "d", "result", "GRANTED",
                "duration_ms", duration)).isEmpty());
    }

    @Test void acceptsSignedAndLargeIntegersButRejectsUnknownResult() {
        var fields = new java.util.HashMap<>(Map.of("user", "u", "door", "d", "result", "GRANTED",
                "duration_ms", "9223372036854775808"));
        assertEquals(new BigInteger("9223372036854775808"), Classifiers.access(fields).orElseThrow().durationMs());
        fields.put("duration_ms", "-1");
        assertEquals(BigInteger.valueOf(-1), Classifiers.access(fields).orElseThrow().durationMs());
        fields.put("result", "UNKNOWN");
        assertTrue(Classifiers.access(fields).isEmpty());
    }
}
