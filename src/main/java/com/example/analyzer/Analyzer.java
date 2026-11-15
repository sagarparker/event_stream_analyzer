package com.example.analyzer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Path;
import java.util.List;

public final class Analyzer {
    private final LineParser parser;
    private final List<RecordProcessor<?>> processors;
    private final List<ResultWriter> writers;

    public Analyzer(LineParser parser, List<RecordProcessor<?>> processors, List<ResultWriter> writers) {
        this.parser = parser;
        this.processors = List.copyOf(processors);
        this.writers = List.copyOf(writers);
    }

    /** Accumulates records without closing the caller's reader; skips NUL-marked damaged lines. */
    public void analyze(Reader input) throws IOException {
        var reader = input instanceof BufferedReader buffered ? buffered : new BufferedReader(input);
        String line;
        boolean firstLine = true;
        while ((line = reader.readLine()) != null) {
            if (firstLine && line.startsWith("\uFEFF")) {
                line = line.substring(1);
            }
            firstLine = false;
            if (line.indexOf('\u0000') >= 0) {
                continue;
            }
            var fields = parser.parse(line);
            if (fields.isPresent()) {
                for (var processor : processors) {
                    if (processor.process(fields.get())) {
                        break;
                    }
                }
            }
        }
    }

    public void writeResults(Path directory) throws IOException {
        for (var processor : processors) {
            var result = processor.result();
            for (var writer : writers) {
                writer.write(directory, processor.outputName(), result);
            }
        }
    }
}
