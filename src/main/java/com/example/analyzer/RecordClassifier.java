package com.example.analyzer;

import java.util.Map;
import java.util.Optional;

/** Creates a typed record only when all required fields have valid values. */
@FunctionalInterface
public interface RecordClassifier<T> {
    Optional<T> classify(Map<String, String> fields);
}
