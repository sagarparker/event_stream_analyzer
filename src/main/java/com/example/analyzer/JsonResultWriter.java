package com.example.analyzer;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class JsonResultWriter implements ResultWriter {
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    @Override
    public void write(Path directory, String name, Map<String, Object> result) throws IOException {
        Files.createDirectories(directory);
        var printer = new DefaultPrettyPrinter();
        var indenter = new DefaultIndenter("  ", "\n");
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        String json = result.isEmpty() ? "{}" : mapper.writer(printer).writeValueAsString(result);
        Files.writeString(directory.resolve(name + ".json"), json + "\n", StandardCharsets.UTF_8);
    }
}
