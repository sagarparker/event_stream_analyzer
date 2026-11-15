package com.example.analyzer;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import static com.example.analyzer.EventRecords.*;

public final class AccessAggregator implements Aggregator<AccessRecord> {
    private static final class DoorStats {
        final List<BigInteger> times = new ArrayList<>();
        final Map<AccessResult, Long> results = new EnumMap<>(AccessResult.class);
        final Map<String, Long> deniedUsers = new TreeMap<>();
    }

    private final Map<String, DoorStats> doors = new TreeMap<>();

    @Override
    public void accept(AccessRecord record) {
        var stats = doors.computeIfAbsent(record.door(), key -> new DoorStats());
        stats.times.add(record.durationMs());
        stats.results.merge(record.result(), 1L, Long::sum);
        if (record.result() == AccessResult.DENIED) {
            stats.deniedUsers.merge(record.user(), 1L, Long::sum);
        }
    }

    @Override
    public Map<String, Object> result() {
        var result = new TreeMap<String, Object>();
        doors.forEach((door, stats) -> {
            var sorted = stats.times.stream().sorted().toList();
            var times = Map.of("min", sorted.get(0), "50_percentile", percentile(sorted, 50),
                    "90_percentile", percentile(sorted, 90), "99_percentile", percentile(sorted, 99),
                    "max", sorted.get(sorted.size() - 1));
            var counts = Map.of("GRANTED", stats.results.getOrDefault(AccessResult.GRANTED, 0L),
                    "DENIED", stats.results.getOrDefault(AccessResult.DENIED, 0L));
            var flagged = stats.deniedUsers.entrySet().stream().filter(entry -> entry.getValue() >= 3)
                    .map(Map.Entry::getKey).toList();
            result.put(door, Map.of("decision_times", times, "results", counts, "flagged_users", flagged));
        });
        return result;
    }

    private BigInteger percentile(List<BigInteger> sorted, int percent) {
        int index = (int) ((percent * (long) sorted.size() + 99) / 100 - 1);
        return sorted.get(index);
    }
}
