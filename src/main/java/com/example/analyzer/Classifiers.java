package com.example.analyzer;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;
import java.util.Optional;
import static com.example.analyzer.EventRecords.*;

public final class Classifiers {
    private static final int MAX_DECIMAL_PRECISION = 1024;
    private static final int MAX_DECIMAL_SCALE = 1024;
    private Classifiers() { }

    public static Optional<SensorReading> sensor(Map<String, String> fields) {
        if (!hasValues(fields, "sensor", "reading")) {
            return Optional.empty();
        }
        try {
            var reading = new BigDecimal(fields.get("reading")).stripTrailingZeros();
            // Bound arithmetic work and output size before the value enters an aggregator.
            if (reading.precision() > MAX_DECIMAL_PRECISION
                    || reading.scale() < -MAX_DECIMAL_SCALE || reading.scale() > MAX_DECIMAL_SCALE) {
                return Optional.empty();
            }
            return Optional.of(new SensorReading(fields.get("sensor"), reading));
        } catch (NumberFormatException | ArithmeticException e) {
            return Optional.empty();
        }
    }

    public static Optional<DeviceEvent> device(Map<String, String> fields) {
        if (!hasValues(fields, "device", "severity")) {
            return Optional.empty();
        }
        try {
            return Optional.of(new DeviceEvent(fields.get("device"), Severity.valueOf(fields.get("severity"))));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static Optional<AccessRecord> access(Map<String, String> fields) {
        if (!hasValues(fields, "user", "door", "result", "duration_ms")) {
            return Optional.empty();
        }
        try {
            return Optional.of(new AccessRecord(fields.get("user"), fields.get("door"),
                    AccessResult.valueOf(fields.get("result")), new BigInteger(fields.get("duration_ms"))));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static boolean hasValues(Map<String, String> fields, String... keys) {
        for (String key : keys) {
            if (!fields.containsKey(key) || fields.get(key).isBlank()) {
                return false;
            }
        }
        return true;
    }
}
