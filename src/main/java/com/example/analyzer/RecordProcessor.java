package com.example.analyzer;

import java.util.Map;

public final class RecordProcessor<T> {
    private final String outputName;
    private final RecordClassifier<T> classifier;
    private final Aggregator<T> aggregator;

    public RecordProcessor(String outputName, RecordClassifier<T> classifier, Aggregator<T> aggregator) {
        this.outputName = outputName;
        this.classifier = classifier;
        this.aggregator = aggregator;
    }

    public boolean process(Map<String, String> fields) {
        var record = classifier.classify(fields);
        record.ifPresent(aggregator::accept);
        return record.isPresent();
    }

    public String outputName() { return outputName; }
    public Map<String, Object> result() { return aggregator.result(); }
}
