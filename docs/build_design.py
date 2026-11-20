"""Rebuild design.pdf from the text below and the PlantUML-rendered diagram."""
from pathlib import Path
from reportlab.lib import colors
from reportlab.lib.pagesizes import letter, landscape
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.platypus import (
    BaseDocTemplate, PageTemplate, Frame, Paragraph, Spacer, PageBreak,
    NextPageTemplate, Image,
)

ROOT = Path(__file__).resolve().parent
styles = getSampleStyleSheet()
styles.add(ParagraphStyle('Body', fontName='Helvetica', fontSize=10.5, leading=15, spaceAfter=9))
styles.add(ParagraphStyle('TitleLocal', fontName='Helvetica-Bold', fontSize=25, leading=29, spaceAfter=15))
styles.add(ParagraphStyle('SectionLocal', fontName='Helvetica-Bold', fontSize=18, leading=23, spaceBefore=14, spaceAfter=10, keepWithNext=True))
styles.add(ParagraphStyle('SubsectionLocal', fontName='Helvetica-Bold', fontSize=12, leading=16, spaceBefore=10, spaceAfter=6, keepWithNext=True))
styles.add(ParagraphStyle('SubtitleLocal', fontName='Helvetica', fontSize=11, leading=15, spaceAfter=12))


def footer(canvas, doc):
    canvas.setStrokeColor(colors.HexColor('#CBD5E1'))
    canvas.line(42, 34, canvas._pagesize[0] - 42, 34)
    canvas.setFillColor(colors.HexColor('#475569'))
    canvas.setFont('Helvetica', 8)
    canvas.drawString(42, 22, 'Event Stream Analyzer | Design report')
    canvas.drawRightString(canvas._pagesize[0] - 42, 22, str(doc.page))


def template(name, size):
    width, height = size
    return PageTemplate(id=name, pagesize=size,
                        frames=[Frame(42, 45, width - 84, height - 85, leftPadding=0,
                                      bottomPadding=0, rightPadding=0, topPadding=0)], onPage=footer)


doc = BaseDocTemplate(str(ROOT / 'design.pdf'), pagesize=letter,
                      title='Event Stream Analyzer: Design', author='')
doc.addPageTemplates([template('text', letter), template('diagram', landscape(letter))])
story = []


def p(text, style='Body'):
    story.append(Paragraph(text, styles[style]))


def section(text):
    p(text, 'SectionLocal')


def h(text):
    p(text, 'SubsectionLocal')


p('Event Stream Analyzer', 'TitleLocal')
p('Design, pattern choices, and extension plan', 'SubtitleLocal')
section('1. Problem Statement')
p('A building event file mixes measurements, device alerts, and badge attempts. The program must separate valid records, skip damaged lines without interrupting the run, and summarize each type in its own JSON file. A reading belongs to a sensor name, an alert to a device and severity, and an access attempt to a door. Each group needs different statistics. The CLI must also handle missing input and filesystem failures clearly.')
p('The implementation targets Java 17 and uses Jackson only for JSON output. EventStreamAnalyzer assembles the application; Analyzer streams the file; the parser, classifiers, aggregators, and writer each handle one stage. JUnit 5 tests exercise those stages separately and together.')
section('2. Pattern Selection and Justification')
h('Strategy')
p('LineParser and ResultWriter define interchangeable input and output behavior. KeyValueLineParser and JsonResultWriter are the current implementations. RecordClassifier&lt;T&gt; supplies validation and construction through Classifiers method references. Aggregator&lt;T&gt; supplies the per-type summary strategy. Constructor injection keeps each processor independent of those implementations.')
p('A direct call to a concrete parser and serializer would require fewer interfaces today. Strategy fits here because adding input and output formats is an explicit requirement. A JSON Lines parser can return the same field map, and an additional writer can consume the same result maps. Unit tests can substitute small in-memory implementations.')
h('Chain of Responsibility')
p('Analyzer traverses an ordered list of RecordProcessor&lt;?&gt; handlers. Each handler asks its classifier for a typed record. On success it updates its aggregator and returns true, stopping traversal; on failure the next handler gets a chance. The list implements the chain without next-handler pointers. EventStreamAnalyzer registers sensor, device, then access handlers.')
p('A switch or growing if/else block would be shorter for three fixed record types. The chain keeps dispatch unchanged when another type is added and keeps type-specific validation out of Analyzer. Generics ensure a processor passes its classifier result to the matching aggregator.')

story.append(PageBreak())
section('3. Consequences / Trade-offs')
h('Strategy')
p('The parser, classifier, aggregator, and writer can be replaced independently. This makes new formats easier to add and allows tests to substitute in-memory implementations.')
p('The cost is more interfaces and constructor wiring. The shared map contracts also need discipline: input values must stay strings, while output maps contain nested maps, lists, and numbers. That output structure is flexible but less type-safe than dedicated response classes. CSV will need an explicit flattening policy for nested data.')
h('Chain of Responsibility')
p('Each handler owns its classification and aggregation decision. Adding a record type changes registration in EventStreamAnalyzer rather than the dispatch logic in Analyzer. The same handler order is used consistently for every input line.')
p('The trade-off is order dependence: overlapping valid records go to the first matching handler. Each line can visit every classifier, and a new handler must be registered deliberately. The order is documented and tested. This is a small synchronous chain, so a separate handler superclass or linked-chain builder would add little value.')
h('Calculation and validation decisions')
p('Sensors use decimal arithmetic and population variance: (N * sum(x squared) - sum(x) squared) / N squared. The numerator is exact. Averages divide directly to one decimal place; deviation uses an integer square root and a squared midpoint comparison on the exact variance fraction. This avoids intermediate precision loss. Final statistics round half-up to one decimal place, with integral values serialized without a decimal point. An even sensor median averages both central values. Access percentiles instead use nearest-rank index ceil(p*N/100)-1, computed with integer arithmetic.')
p('The parser requires ts first and rejects malformed fields and duplicate keys. EventStreamAnalyzer replaces invalid UTF-8 with a NUL marker; Analyzer discards NUL-containing lines and removes a BOM only at the start of the file. Sensor values normalize trailing zeros and must have at most 1024 significant digits and scale between -1024 and 1024. These explicit resource limits prevent pathological exponents from crashing arithmetic or creating enormous output. Access durations remain signed integers. Empty types produce {}; JSON keys are sorted.')
p('Exact medians and percentiles retain measurements and sort each group at output. Device totals and denied-user counters retain only grouping state. Summary maps trade compile-time schema checks for one writer contract shared across record types.', 'Body')
p('Tests cover parsing, each classifier and aggregator, numerical edges, malformed lines, precedence, empty output, the sample file, CLI errors, writer failures, and injected strategies. File reads finish before output writing starts; output writes are sequential and are not an atomic transaction.', 'Body')

for title, filename, caption in [
    ('4. UML Class Diagram', 'class-diagram.png',
     'Application structure: injected collaborators, Strategy interfaces, and the ordered handler chain.'),
    ('4. UML Class Diagram (continued)', 'record-types.png',
     'Record implementations: creation and consumption dependencies, aggregation strategies, and owned door state.'),
]:
    story.extend([NextPageTemplate('diagram'), PageBreak()])
    section(title)
    p(caption, 'Body')
    img = Image(str(ROOT / filename))
    width, height = landscape(letter)
    scale = min((width - 84) / img.imageWidth, (height - 175) / img.imageHeight)
    img.drawWidth = img.imageWidth * scale
    img.drawHeight = img.imageHeight * scale
    story.append(img)

story.extend([NextPageTemplate('text'), PageBreak()])
section('5. Extensibility')
h('Network Logs: a new record type')
p('Add NetworkLog, NetworkLogClassifier implementing RecordClassifier&lt;NetworkLog&gt;, and NetworkLogAggregator implementing Aggregator&lt;NetworkLog&gt;. Validate bytes_in, bytes_out, and interface in the new classifier. Register a network RecordProcessor in EventStreamAnalyzer.createAnalyzer(); JsonResultWriter will create network.json automatically. Give it priority over device events if network lines may also carry severity and device. Separate classifier classes and current static method references both satisfy the same interface. Add classifier, aggregator, and mixed-input tests.')
h('JSON Lines: a new input format')
p('Add JsonLinesParser implementing LineParser, using Jackson to turn one JSON object into the same scalar string map. Return Optional.empty() for malformed JSON, duplicate keys, or nested values. Replace the parser registration in EventStreamAnalyzer.createAnalyzer(), adding a CLI format option in EventStreamAnalyzer only if both formats must be selectable. Existing classifiers and aggregators stay unchanged. Test numbers, text, invalid JSON, and missing required fields.')
h('CSV alongside JSON: a new output format')
p('Add CsvResultWriter implementing ResultWriter and register it alongside JsonResultWriter in EventStreamAnalyzer.createAnalyzer(). Flatten summaries into group,path,value rows. Use escaped JSON Pointer paths for object keys and indices for list entries. Quote fields containing commas, quotes, or newlines and double embedded quotes. Define empty-container markers and emit headers for empty summaries. Add escaping, flattening, empty-output, and dual-writer tests. Aggregators and traversal need no changes; a format selector would change only CLI parsing and registration in EventStreamAnalyzer.')
p('These extensions change composition at the entry point and add implementations of existing contracts. Their behavior belongs in new classes, leaving the existing parsing, classification, aggregation, and traversal logic intact.', 'Body')
doc.build(story)
print(ROOT / 'design.pdf')
