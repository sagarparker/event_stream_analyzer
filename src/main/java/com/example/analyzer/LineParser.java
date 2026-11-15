package com.example.analyzer;

import java.util.Map;
import java.util.Optional;

/** Parses one whole line; an empty result means the line is malformed and should be skipped. */
public interface LineParser {
    Optional<Map<String, String>> parse(String line);
}
