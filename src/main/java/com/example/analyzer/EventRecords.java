package com.example.analyzer;

import java.math.BigDecimal;
import java.math.BigInteger;

public final class EventRecords {
    private EventRecords() { }

    // Declaration order is also the severity tie-break order.
    public enum Severity { CRITICAL, ERROR, WARN, INFO }
    public enum AccessResult { GRANTED, DENIED }
    public record SensorReading(String sensor, BigDecimal reading) { }
    public record DeviceEvent(String device, Severity severity) { }
    public record AccessRecord(String user, String door, AccessResult result, BigInteger durationMs) { }
}
