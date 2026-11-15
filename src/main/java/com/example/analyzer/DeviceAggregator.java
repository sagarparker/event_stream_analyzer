package com.example.analyzer;

import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;
import static com.example.analyzer.EventRecords.*;

public final class DeviceAggregator implements Aggregator<DeviceEvent> {
    private final Map<Severity, Long> bySeverity = new EnumMap<>(Severity.class);
    private final Map<String, Map<Severity, Long>> byDevice = new TreeMap<>();

    @Override
    public void accept(DeviceEvent record) {
        bySeverity.merge(record.severity(), 1L, Long::sum);
        byDevice.computeIfAbsent(record.device(), key -> new EnumMap<>(Severity.class))
                .merge(record.severity(), 1L, Long::sum);
    }

    @Override
    public Map<String, Object> result() {
        if (byDevice.isEmpty()) {
            return Map.of();
        }
        var severities = new TreeMap<String, Object>();
        for (var severity : Severity.values()) {
            severities.put(severity.name(), bySeverity.getOrDefault(severity, 0L));
        }
        var devices = new TreeMap<String, Object>();
        byDevice.forEach((device, counts) -> {
            Severity mostFrequent = Severity.CRITICAL;
            long highest = -1;
            long total = 0;
            for (var severity : Severity.values()) {
                long count = counts.getOrDefault(severity, 0L);
                total += count;
                if (count > highest) {
                    highest = count;
                    mostFrequent = severity;
                }
            }
            devices.put(device, Map.of("total", total, "most_frequent_severity", mostFrequent.name()));
        });
        return Map.of("by_severity", severities, "by_device", devices);
    }
}
