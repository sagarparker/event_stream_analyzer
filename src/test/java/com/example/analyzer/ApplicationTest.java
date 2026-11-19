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
        assertEquals(0, EventStreamAnalyzer.run(new String[]{"--file", "examples/events.txt", "--outdir", temp.toString()},
                new PrintStream(errors)));
        assertEquals("", errors.toString());
        for (String name : List.of("sensors", "devices", "access")) {
            try (var expected = getClass().getResourceAsStream("/expected/" + name + ".json")) {
                assertNotNull(expected);
                assertEquals(mapper.readTree(expected), mapper.readTree(temp.resolve(name + ".json").toFile()), name);
            }
        }
    }

    @Test void emptyAndInvalidOnlyInputsCreateThreeEmptyObjects() throws Exception {
        for (String input : List.of("", "broken\nts=now sensor=x reading=abc\n")) {
            var analyzer = EventStreamAnalyzer.createAnalyzer();
            analyzer.analyze(new StringReader(input));
            analyzer.writeResults(temp);
            for (String name : List.of("sensors", "devices", "access")) {
                assertEquals("{}\n", Files.readString(temp.resolve(name + ".json")));
            }
        }
    }

    @Test void firstValidClassificationWinsAndInvalidCandidateFallsThrough() throws Exception {
        var analyzer = EventStreamAnalyzer.createAnalyzer();
        analyzer.analyze(new StringReader("ts=n sensor=x reading=1 severity=INFO device=d\n"
                + "ts=n sensor=x reading=bad severity=ERROR device=d\n"));
        analyzer.writeResults(temp);
        assertEquals(1, mapper.readTree(temp.resolve("sensors.json").toFile()).path("x").path("count").asInt());
        var counts = mapper.readTree(temp.resolve("devices.json").toFile()).path("by_severity");
        assertEquals(1, counts.path("ERROR").asInt());
        assertEquals(0, counts.path("INFO").asInt());
    }

    @Test void outputHasTwoSpaceIndentationAndIntegralSensorValues() throws Exception {
        var analyzer = EventStreamAnalyzer.createAnalyzer();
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
        assertNotEquals(0, EventStreamAnalyzer.run(args, new PrintStream(errors)));
        assertTrue(errors.toString().contains("Error:"));
        assertTrue(errors.toString().contains("Usage:"));
    }

    @Test void missingInputAndDirectoryInputAreErrors() {
        for (Path input : List.of(temp.resolve("missing.txt"), temp)) {
            var errors = new ByteArrayOutputStream();
            assertEquals(1, EventStreamAnalyzer.run(new String[]{"--file", input.toString()}, new PrintStream(errors)));
            assertTrue(errors.toString().contains("not a regular file"));
        }
    }

    @Test void outputIoFailureReturnsError() throws Exception {
        var input = Files.writeString(temp.resolve("input.txt"), "");
        var blocked = Files.writeString(temp.resolve("blocked"), "file");
        var errors = new ByteArrayOutputStream();
        assertEquals(1, EventStreamAnalyzer.run(new String[]{"--file", input.toString(), "--outdir", blocked.toString()},
                new PrintStream(errors)));
        assertTrue(errors.toString().contains("FileAlreadyExistsException"));
    }

    @Test void malformedUtf8OnlyDropsTheDamagedLine() throws Exception {
        var bytes = new ByteArrayOutputStream();
        bytes.write("ts=1 sensor=t reading=1\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        bytes.write("ts=2 sensor=t reading=999 msg=\"".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        bytes.write(new byte[]{(byte) 0xff, (byte) 0xfe});
        bytes.write("\"\r\nts=3 sensor=t reading=3\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Path input = Files.write(temp.resolve("damaged.txt"), bytes.toByteArray());
        var errors = new ByteArrayOutputStream();
        assertEquals(0, EventStreamAnalyzer.run(new String[]{"--file", input.toString(), "--outdir", temp.toString()},
                new PrintStream(errors)));
        assertEquals("", errors.toString());
        var stats = mapper.readTree(temp.resolve("sensors.json").toFile()).path("t");
        assertEquals(2, stats.path("count").asInt());
        assertEquals(2, stats.path("average").asInt());
        assertEquals(0, mapper.readTree(temp.resolve("devices.json").toFile()).size());
        assertEquals(0, mapper.readTree(temp.resolve("access.json").toFile()).size());
    }

    @Test void leadingBomPreservesTheFirstRecordAndUnicodeNames() throws Exception {
        Path input = Files.writeString(temp.resolve("bom.txt"),
                "\uFEFFts=1 sensor=温度 reading=1\nts=2 sensor=温度 reading=3\n");
        var errors = new ByteArrayOutputStream();
        assertEquals(0, EventStreamAnalyzer.run(new String[]{"--file", input.toString(), "--outdir", temp.toString()},
                new PrintStream(errors)));
        assertEquals("", errors.toString());
        assertEquals(2, mapper.readTree(temp.resolve("sensors.json").toFile()).path("温度").path("count").asInt());
    }

    @Test void extremeDecimalsAreSkippedWithoutLosingValidRecords() throws Exception {
        var input = Files.writeString(temp.resolve("numbers.txt"), """
                ts=1 sensor=t reading=1e999999999
                ts=2 sensor=t reading=1e-999999999
                ts=3 sensor=t reading=10e2147483647
                ts=4 sensor=t reading=1e100000
                ts=5 sensor=t reading=2
                ts=6 sensor=t reading=4
                """);
        var errors = new ByteArrayOutputStream();
        assertEquals(0, EventStreamAnalyzer.run(new String[]{"--file", input.toString(), "--outdir", temp.toString()},
                new PrintStream(errors)));
        assertEquals("", errors.toString());
        var stats = mapper.readTree(temp.resolve("sensors.json").toFile()).path("t");
        assertEquals(2, stats.path("count").asInt());
        assertEquals(3, stats.path("average").asInt());
        assertEquals(1, stats.path("std_dev").asInt());
    }

    @Test void jsonKeysAreSortedAtEveryNestingLevel() throws Exception {
        var writer = new JsonResultWriter();
        writer.write(temp, "sorted", Map.of("z", 1, "a", Map.of("y", 2, "b", 3)));
        String json = Files.readString(temp.resolve("sorted.json"));
        assertTrue(json.indexOf("\"a\"") < json.indexOf("\"z\""));
        assertTrue(json.indexOf("\"b\"") < json.indexOf("\"y\""));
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
