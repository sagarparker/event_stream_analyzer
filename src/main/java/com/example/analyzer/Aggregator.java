package com.example.analyzer;

import java.util.Map;

/** Accumulates valid typed records and returns a JSON-compatible summary without consuming state. */
public interface Aggregator<T> {
    void accept(T record);
    Map<String, Object> result();
}
