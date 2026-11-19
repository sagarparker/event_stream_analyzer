package com.example.analyzer;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

public final class EventStreamAnalyzer {
    private EventStreamAnalyzer() { }

    public static void main(String[] args) {
        System.exit(run(args, System.err));
    }

    static Analyzer createAnalyzer() {
        return new Analyzer(new KeyValueLineParser(), List.of(
                new RecordProcessor<>("sensors", Classifiers::sensor, new SensorAggregator()),
                new RecordProcessor<>("devices", Classifiers::device, new DeviceAggregator()),
                new RecordProcessor<>("access", Classifiers::access, new AccessAggregator())),
                List.of(new JsonResultWriter()));
    }

    static int run(String[] args, PrintStream error) {
        try {
            var options = new HashMap<String, String>();
            var allowed = Set.of("--file", "--outdir");
            for (int i = 0; i < args.length; i += 2) {
                String key = args[i];
                if (!allowed.contains(key)) {
                    throw new IllegalArgumentException("Unknown argument: " + key);
                }
                if (i + 1 == args.length || args[i + 1].startsWith("--") || args[i + 1].isBlank()) {
                    throw new IllegalArgumentException("Missing value for " + key);
                }
                if (options.putIfAbsent(key, args[i + 1]) != null) {
                    throw new IllegalArgumentException("Duplicate argument: " + key);
                }
            }
            if (!options.containsKey("--file")) {
                throw new IllegalArgumentException("Missing required argument --file");
            }
            var input = Path.of(options.get("--file"));
            if (!Files.isRegularFile(input)) {
                throw new IllegalArgumentException("Input file does not exist or is not a regular file: " + input);
            }
            var analyzer = createAnalyzer();
            // A NUL marks decoding damage so Analyzer can discard only that line.
            var decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE)
                    .replaceWith("\u0000");
            try (var reader = new InputStreamReader(Files.newInputStream(input), decoder)) {
                analyzer.analyze(reader);
            }
            analyzer.writeResults(Path.of(options.getOrDefault("--outdir", ".")));
            return 0;
        } catch (InvalidPathException e) {
            error.println("Error: Invalid path: " + e.getInput());
        } catch (IOException e) {
            error.println("Error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        } catch (IllegalArgumentException | ArithmeticException | SecurityException e) {
            error.println("Error: " + e.getMessage());
        }
        error.println("Usage: java -jar Sagar_Parker_EventStreamAnalyzer.jar --file <filename.txt> [--outdir <directory>]");
        return 1;
    }
}
