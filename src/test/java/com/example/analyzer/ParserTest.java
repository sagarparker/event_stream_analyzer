package com.example.analyzer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ParserTest {
    private final LineParser parser = new KeyValueLineParser();

    @Test void readsQuotedSpacesAndExtraEquals() {
        var fields = parser.parse("ts=now severity=INFO device=lock msg=\"Heartbeat OK = yes\" extra=a=b").orElseThrow();
        assertEquals("Heartbeat OK = yes", fields.get("msg"));
        assertEquals("a=b", fields.get("extra"));
    }

    @Test void acceptsWhitespaceAndEmptyQuotedExtra() {
        var fields = parser.parse("  ts=now\tsensor=\"room temp\"  reading=-1.25 empty=\"\"  ").orElseThrow();
        assertEquals("room temp", fields.get("sensor"));
        assertEquals("", fields.get("empty"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "corrupt", "ts=now ###CORRUPTED### !!!", "ts=now msg=\"open",
            "ts=now msg=\"ok\"junk", "ts=now reading=1\"bad", "ts=now sensor=x sensor=y reading=2",
            "sensor=x reading=2", "ts=\"\" sensor=x reading=2", "ts=now key=", "ts=now =value"})
    void rejectsMalformedWholeLines(String line) {
        assertTrue(parser.parse(line).isEmpty(), line);
    }

    @Test void ignoresTimestampSyntax() {
        assertTrue(parser.parse("ts=anything sensor=x reading=1").isPresent());
    }
}
