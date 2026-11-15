package com.example.analyzer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

public interface ResultWriter {
    void write(Path directory, String name, Map<String, Object> result) throws IOException;
}
