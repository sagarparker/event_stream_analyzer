# Event Stream Analyzer

This project summarizes IoT and smart-building events from a text file. It is
implemented in Java 17 using Maven, Jackson for JSON output, and JUnit 5 for tests.

## Implementation

The application processes three record types:

| Record type | Grouping | Summary |
| --- | --- | --- |
| Sensor reading | Sensor name | Count, minimum, median, average, maximum, population standard deviation |
| Device event | Severity and device | Event counts and each device's most frequent severity |
| Access record | Door | Decision-time minimum, maximum and percentiles, result counts, flagged users |

Input consists of space-separated `key=value` fields, starting with `ts`.
Double quotes allow spaces in values. Timestamps and extra fields do not affect
the summaries. Malformed records are skipped, including lines with invalid UTF-8;
a leading BOM is accepted. A record matching several types goes to the first
valid classifier in the order sensor, device, access.

Sensor statistics use decimal arithmetic and half-up rounding to one decimal
place. Integral results are written without a decimal point. An even-sized
median averages the two middle values; standard deviation uses the population
formula, dividing by N.

Access percentiles use nearest rank: sort N durations and select the value at
zero-based index `ceil(p / 100 * N) - 1`. For `[10, 20, 30, 40]`, the 50th
percentile is 20, while the median is 25. Users are flagged after three or more
denials at the same door. Severity ties use CRITICAL > ERROR > WARN > INFO.

## Design

Parsing, classification, aggregation, and output have separate responsibilities.
Strategy interfaces allow different parsers, aggregators, and writers. An ordered
Chain of Responsibility dispatches each record to a matching processor.
`EventStreamAnalyzer.createAnalyzer()` registers these components.

The [design report](docs/design.pdf) explains the pattern choices, trade-offs,
and extensions for Network Logs, JSON Lines, and CSV. The two UML diagrams are
rendered from [PlantUML source](docs/class-diagram.puml).

## Build and execution

Requires JDK 17 or newer. The Maven wrapper downloads Maven on its first run.

```sh
./mvnw clean package
java -jar target/Sagar_Parker_EventStreamAnalyzer.jar --file examples/events.txt --outdir results
```

On Windows, build with `mvnw.cmd clean package`.

`--file` is required; `--outdir` defaults to the current directory. Each run writes
`sensors.json`, `devices.json`, and `access.json` with two-space indentation.
Types with no valid records produce `{}`. Existing output files are replaced.
Invalid arguments or I/O failures print an error and return a nonzero exit code.

## Verification

```sh
./mvnw test
```

All 69 JUnit cases pass on JDK 17 and JDK 26. Tests cover the parser, classifiers,
each aggregator, CLI errors, encoding recovery, rounding boundaries, and complete
JSON output for the sample input.

## Limitations

Exact medians and percentiles retain measurements in memory. Sensor values are
limited to 1024 significant digits and a normalized decimal scale from -1024 to
1024. Output files are written sequentially, so an I/O failure can leave partial
results.
