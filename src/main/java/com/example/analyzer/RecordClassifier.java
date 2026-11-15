package com.example.analyzer;

import java.util.Map;
import java.util.Optional;

@FunctionalInterface
public interface RecordClassifier<T> {
    Optional<T> classify(Map<String, String> fields);
}
