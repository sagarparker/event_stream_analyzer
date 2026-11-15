package com.example.analyzer;

import java.util.Map;

public interface Aggregator<T> {
    void accept(T record);
    Map<String, Object> result();
}
