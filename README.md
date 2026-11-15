# Event Stream Analyzer

A Java command-line program that reads smart-building events and writes sensor,
device, and door-access summaries. Requires JDK 17 or newer. Jackson handles JSON;
the parser and aggregation logic use the Java standard library.

## Build and run

On macOS or Linux:

```sh
./mvnw clean package
java -jar target/analyzer.jar --file examples/events.txt --outdir results
```

On Windows, use `mvnw.cmd clean package` for the build. The Maven wrapper downloads
Maven on its first run, so the first build needs internet access. If Maven is
already installed, `mvn clean package` works too.

The wrapper pins Maven 3.9.14, which includes fixes for Maven's startup warnings
on newer JDKs. The executable JAR uses the classpath, so packaging excludes
dependency module descriptors and manifests while merging their license,
notice, and service files.

`--file` is required. `--outdir` defaults to the current directory and is created
if needed. Paths containing spaces must be quoted. Each run replaces
`sensors.json`, `devices.json`, and `access.json` in the selected directory.
All three files are written, including `{}` for types with no valid records.
Output is UTF-8 JSON with two-space indentation, sorted object keys, and a final newline.

Missing inputs, invalid arguments, and I/O failures produce an error on stderr
and exit with status 1. Successful processing exits with status 0. Bad event lines
are skipped without logging. Filesystem output is not transactional: an I/O
failure during writing can leave some output files updated.

## Input and calculation rules

Each line starts with `ts=value`, followed by whitespace-separated `key=value`
fields. Double quotes allow spaces in values, such as `msg="Heartbeat OK"`.
Escaped quotes are outside the assignment's input grammar. Extra fields are
ignored after the entire line has passed syntax validation. Timestamps are
required first but their format is not validated or used in calculations.

Input is UTF-8; a leading byte-order mark (BOM) is accepted. Malformed UTF-8
sequences are replaced internally with a NUL marker, and the entire affected
line is skipped. Literal NUL-containing lines are also treated as corrupted.
Later valid lines are still processed, including when the input uses CRLF.

The parser rejects malformed field syntax, unterminated quotes, duplicate keys,
and empty timestamps. Classification rejects missing or blank required values,
invalid numbers, unknown severity levels, and unknown access results. Empty
quoted values are allowed for unused fields. Severity and result names are case
sensitive. Sensor readings accept decimal and scientific notation, including
signed numbers, but reject NaN and infinity. After removing trailing zeros,
sensor values must have at most 1024 significant digits and a decimal scale
between -1024 and 1024 (inclusive). Values outside these resource limits are
skipped to keep arithmetic and output sizes bounded. Access durations must be integers;
signed values are accepted because the specification does not impose a range.
They use `BigInteger` to avoid truncating large durations.

When a line satisfies multiple classifications, the first valid match wins in
this order: sensor, device, access. An invalid candidate does not prevent a later
valid classification. These overlap and duplicate-key choices fill gaps in the
specification and are covered by tests.

- Sensors are grouped by their supplied names. Median averages the two central
  values for an even count. Standard deviation is the population value (divide
  by N). Decimal arithmetic uses `BigDecimal`. Averages divide directly to one decimal
  place. Standard deviation uses an exact variance fraction, an integer square
  root, and a squared midpoint comparison to round to the nearest tenth. This
  avoids losing integer or fractional digits through an intermediate precision
  limit. Final statistics use half-up rounding to one decimal place. Results that are integers have no decimal point, including zero.
- Device severity totals include all four severity names, with zero for absent
  severities when device records exist. A device's most frequent severity breaks
  ties using CRITICAL > ERROR > WARN > INFO.
- Access percentiles use nearest rank: sort N durations, then take the value at
  zero-based index `ceil(p / 100 * N) - 1`. For `[10, 20, 30, 40]`, the 50th
  percentile is 20, while a sensor median for those values is 25. Access output
  includes both GRANTED and DENIED counts. A user is flagged after at least three
  DENIED records on the same door; grants do not reset that count. Flagged user
  lists are sorted for reproducible output.

The assignment's illustrative sensor JSON includes values such as `21.0` and
`5.0`, despite the text requiring integral results without a decimal point. This
implementation follows the written rule and writes `21` and `5`.

## Design

The design report is [docs/design.pdf](docs/design.pdf). Its UML diagrams are
rendered from [docs/class-diagram.puml](docs/class-diagram.puml) with PlantUML;
the rendered images show [application structure](docs/class-diagram.png) and
[typed record dependencies](docs/record-types.png).

`Main.createAnalyzer()` registers parser, processor, and writer dependencies.
`Analyzer` reads one line at a time and passes parsed fields down an ordered
Chain of Responsibility. Each `RecordProcessor<T>` combines a classification
function with a typed aggregator. The first processor to accept a line consumes
it. `LineParser`, `RecordClassifier<T>`, `Aggregator<T>`, and `ResultWriter` provide Strategy
interfaces. Parsing, classification, aggregation, and serialization are separate.

The design report explains the costs of these patterns and the exact changes
needed for Network Logs, JSON Lines, and CSV. No proposed extension is required
to build or run the current program.

The input file is streamed, but exact medians and percentiles keep sensor
readings and access durations in memory. For N retained measurements, storage
is O(N), with O(n log n) sorting per sensor or door at output time. Device counts
and denied-user counts grow with the number of distinct grouping keys. Decimal
arithmetic costs also depend on the number of digits in each value. There is no
parallel processing or approximation.

## Tests

```sh
./mvnw test
```

Verified with a clean build on JDK 17 and JDK 26. The packaged JAR was also
checked directly on Java 17, including default output paths and error exit codes.

The JUnit 5 suite contains 69 executed cases across parser, classification,
aggregation, and application tests. It checks quoted values, malformed lines,
missing keys, invalid enums and numbers, rounding, population deviation,
severity ties, percentile boundaries, door-specific denial flags, empty files,
CLI errors, I/O errors, BOM handling, malformed UTF-8 recovery, numeric resource
limits, high-precision rounding boundaries, and the assignment's sample input. The sample integration test compares
all three output files against complete expected JSON fixtures. Other tests
verify that JSON keys are sorted at every nesting level.

To regenerate the diagram, install PlantUML or download its JAR, then run:

```sh
java -Djava.awt.headless=true -jar /path/to/plantuml.jar -tpng docs/class-diagram.puml
```

The diagram requests PlantUML's Smetana layout engine, so Graphviz is not needed.
The PDF can be rebuilt with Python 3 and ReportLab:

```sh
python3 -m pip install reportlab
python3 docs/build_design.py
```

## Submission files

Include the Java sources, tests, `pom.xml`, Maven wrapper files, `README.md`,
`examples/`, and `docs/` in the repository. Build products under `target/` and
local results under `results/` are ignored. The assignment asks for a GitHub
repository link submitted through Canvas; publishing and Canvas submission
remain separate steps.
