package com.example.analyzer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public final class KeyValueLineParser implements LineParser {
    private static final Pattern FIELD = Pattern.compile("([^\\s=\"]+)=(?:\"([^\"]*)\"|([^\\s\"]+))(?=\\s|$)");

    @Override
    public Optional<Map<String, String>> parse(String line) {
        var fields = new LinkedHashMap<String, String>();
        var matcher = FIELD.matcher(line);
        int position = 0;
        while (position < line.length()) {
            while (position < line.length() && Character.isWhitespace(line.charAt(position))) {
                position++;
            }
            if (position == line.length()) {
                break;
            }
            matcher.region(position, line.length());
            if (!matcher.lookingAt()) {
                return Optional.empty();
            }
            String key = matcher.group(1);
            String value = matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            if (fields.isEmpty() && !key.equals("ts")) {
                return Optional.empty();
            }
            if (fields.putIfAbsent(key, value) != null) {
                return Optional.empty();
            }
            position = matcher.end();
        }
        return fields.isEmpty() || fields.get("ts").isBlank()
                ? Optional.empty() : Optional.of(fields);
    }
}
