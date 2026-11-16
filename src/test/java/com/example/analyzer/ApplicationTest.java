package com.example.analyzer;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class ApplicationTest {
    @TempDir Path temp;
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void sampleEndToEnd() throws Exception {
        var errors = new ByteArrayOutputStream();
        assertEquals(0, Main.run(new String[]{"--file", "examples/events.txt", "--outdir", temp.toString()},
                new PrintStream(errors)));
        assertEquals("", errors.toString());
        var sensors = mapper.readTree(temp.resolve("sensors.json").toFile());
        assertEquals(2, sensors.path("temperature_celsius").path("count").asInt());
        assertEquals(23.3, sensors.path("temperature_celsius").path("median").asDouble());
        assertEquals(1.8, sensors.path("temperature_celsius").path("std_dev").asDouble());
        assertEquals(45, sensors.path("humidity_percent").path("minimum").asInt());
        var devices = mapper.readTree(temp.resolve("devices.json").toFile());
        assertEquals("CRITICAL", devices.path("by_device").path("door-lock-07").path("most_frequent_severity").asText());
        assertEquals("WARN", devices.path("by_device").path("thermostat-01").path("most_frequent_severity").asText());
        var door = mapper.readTree(temp.resolve("access.json").toFile()).path("door-A");
        assertEquals(28, door.path("decision_times").path("50_percentile").asInt());
        assertEquals(35, door.path("decision_times").path("90_percentile").asInt());
        assertEquals(3, door.path("results").path("DENIED").asInt());
        assertEquals("user-42", door.path("flagged_users").get(0).asText());
    }

    @Test void emptyAndInvalidOnlyInputsCreateThreeEmptyObjects() throws Exception {
        for (String input : List.of("", "broken\nts=now sensor=x reading=abc\n")) {
            var analyzer = Main.createAnalyzer();
            analyzer.analyze(new StringReader(input));
            analyzer.writeResults(temp);
            for (String name : List.of("sensors", "devices", "access")) {
                assertEquals("{}\n", Files.readString(temp.resolve(name + ".json")));
            }
        }
    }

    @Test void firstValidClassificationWinsAndInvalidCandidateFallsThrough() throws Exception {
        var analyzer = Main.createAnalyzer();
        analyzer.analyze(new StringReader("ts=n sensor=x reading=1 severity=INFO device=d\n"
                + "ts=n sensor=x reading=bad severity=ERROR device=d\n"));
        analyzer.writeResults(temp);
        assertEquals(1, mapper.readTree(temp.resolve("sensors.json").toFile()).path("x").path("count").asInt());
        var counts = mapper.readTree(temp.resolve("devices.json").toFile()).path("by_severity");
        assertEquals(1, counts.path("ERROR").asInt());
        assertEquals(0, counts.path("INFO").asInt());
    }

    @Test void outputHasTwoSpaceIndentationAndIntegralSensorValues() throws Exception {
        var analyzer = Main.createAnalyzer();
        analyzer.analyze(new StringReader("ts=n sensor=x reading=40.0\n"));
        analyzer.writeResults(temp.resolve("nested"));
        var json = Files.readString(temp.resolve("nested/sensors.json"));
        assertTrue(json.contains("\n  \"x\" : {\n    "));
        assertTrue(json.contains("\"minimum\" : 40"));
        assertFalse(json.contains("40.0"));
        assertEquals(0, mapper.readTree(temp.resolve("nested/devices.json").toFile()).size());
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> badArguments() {
        return List.of(new String[]{}, new String[]{"--outdir", "x"}, new String[]{"--file"},
                new String[]{"--file", "--outdir", "x"}, new String[]{"--wat", "x"},
                new String[]{"--file", "a", "--file", "b"}, new String[]{"--file", ""}).stream()
                .map(args -> org.junit.jupiter.params.provider.Arguments.of((Object) args));
    }

    @ParameterizedTest @MethodSource("badArguments")
    void badCliArgumentsReturnError(String[] args) {
        var errors = new ByteArrayOutputStream();
        assertNotEquals(0, Main.run(args, new PrintStream(errors)));
        assertTrue(errors.toString().contains("Error:"));
        assertTrue(errors.toString().contains("Usage:"));
    }

    @Test void missingInputAndDirectoryInputAreErrors() {
        for (Path input : List.of(temp.resolve("missing.txt"), temp)) {
            var errors = new ByteArrayOutputStream();
            assertEquals(1, Main.run(new String[]{"--file", input.toString()}, new PrintStream(errors)));
            assertTrue(errors.toString().contains("not a regular file"));
        }
    }

    @Test void outputIoFailureReturnsError() throws Exception {
        var input = Files.writeString(temp.resolve("input.txt"), "");
        var blocked = Files.writeString(temp.resolve("blocked"), "file");
        var errors = new ByteArrayOutputStream();
        assertEquals(1, Main.run(new String[]{"--file", input.toString(), "--outdir", blocked.toString()},
                new PrintStream(errors)));
        assertTrue(errors.toString().contains("Error:"));
    }

    @Test void parserAndWriterStrategiesCanBeReplaced() throws Exception {
        var aggregator = new SensorAggregator();
        var outputs = new java.util.HashMap<String, Map<String, Object>>();
        LineParser parser = line -> java.util.Optional.of(Map.of("sensor", "injected", "reading", "8"));
        var analyzer = new Analyzer(parser, List.of(new RecordProcessor<>("custom", Classifiers::sensor, aggregator)),
                List.of((directory, name, data) -> outputs.put(name, data)));
        analyzer.analyze(new StringReader("custom format\n"));
        analyzer.writeResults(temp);
        assertTrue(outputs.get("custom").containsKey("injected"));
    }
}
