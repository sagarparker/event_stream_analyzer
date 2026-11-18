"""Rebuild design.pdf from the text below and the PlantUML-rendered diagram."""
from pathlib import Path
from reportlab.lib import colors
from reportlab.lib.pagesizes import A3, letter, landscape
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.platypus import (
    BaseDocTemplate, PageTemplate, Frame, Paragraph, Spacer, PageBreak,
    NextPageTemplate, Image,
)

ROOT = Path(__file__).resolve().parent
styles = getSampleStyleSheet()
styles.add(ParagraphStyle('Body', fontName='Helvetica', fontSize=10.5, leading=15, spaceAfter=9))
styles.add(ParagraphStyle('TitleLocal', fontName='Helvetica-Bold', fontSize=25, leading=29, spaceAfter=15))
styles.add(ParagraphStyle('SectionLocal', fontName='Helvetica-Bold', fontSize=13, leading=17, spaceBefore=9, spaceAfter=7))
styles.add(ParagraphStyle('SmallLocal', fontName='Helvetica', fontSize=9, leading=12, spaceAfter=7))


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
doc.addPageTemplates([template('text', letter), template('diagram', landscape(A3))])
story = []


def p(text, style='Body'):
    story.append(Paragraph(text, styles[style]))


def h(text):
    p(text, 'SectionLocal')


p('Event Stream Analyzer', 'TitleLocal')
p('Design, pattern choices, and extension plan', 'SectionLocal')
h('Problem statement')
p('A building event file mixes measurements, device alerts, and badge attempts. The program must separate valid records, skip damaged lines without interrupting the run, and summarize each type in its own JSON file. A reading belongs to a sensor name, an alert to a device and severity, and an access attempt to a door. Each group needs different statistics. The CLI must also handle missing input and filesystem failures clearly.')
p('The implementation targets Java 17 and uses Jackson only for JSON output. Main assembles the application; Analyzer streams the file; the parser, classifiers, aggregators, and writer each handle one stage. JUnit 5 tests exercise those stages separately and together.')
h('Pattern 1: Strategy')
p('LineParser and ResultWriter define interchangeable input and output behavior. KeyValueLineParser and JsonResultWriter are the current implementations. RecordClassifier&lt;T&gt; is a third strategy interface: Main supplies Classifiers method references to typed processors. Analyzer receives these collaborators through its constructor.')
p('A direct call to a concrete parser and serializer would require fewer interfaces today. Strategy fits here because adding input and output formats is an explicit requirement. A JSON Lines parser can return the same field map, and an additional writer can consume the same result maps. Unit tests can substitute small in-memory implementations.')
p('The cost is more interfaces and constructor wiring. The shared map contracts also need discipline: input values must stay strings, while output maps contain nested maps, lists, and numbers. That output structure is flexible but less type-safe than dedicated response classes. CSV will need an explicit flattening policy for nested data.')
h('Pattern 2: Chain of Responsibility')
p('Analyzer traverses an ordered list of RecordProcessor&lt;?&gt; handlers. Each handler asks its classifier for a typed record. On success it updates its aggregator and returns true, stopping traversal; on failure the next handler gets a chance. The list implements the chain without next-handler pointers. Main registers sensor, device, then access handlers.')
p('A switch or growing if/else block would be shorter for three fixed record types. The chain keeps dispatch unchanged when another type is added and keeps type-specific validation out of Analyzer. Generics ensure a processor passes its classifier result to the matching aggregator.')
p('The trade-off is order dependence: overlapping valid records go to the first matching handler. Each line can visit every classifier, and a new handler must be registered deliberately. The order is documented and tested. This is a small synchronous chain, so a separate handler superclass or linked-chain builder would add little value.')

story.extend([NextPageTemplate('diagram'), PageBreak()])
p('UML class diagram', 'TitleLocal')
p('Generated with PlantUML from docs/class-diagram.puml. Names match the Java implementation. Strategy roles and the ordered handler chain are labeled explicitly.', 'Body')
img = Image(str(ROOT / 'class-diagram.png'))
width, height = landscape(A3)
scale = min((width - 84) / img.imageWidth, (height - 165) / img.imageHeight)
img.drawWidth = img.imageWidth * scale
img.drawHeight = img.imageHeight * scale
story.append(img)

story.extend([NextPageTemplate('text'), PageBreak()])
p('Extension plan and behavior', 'TitleLocal')
h('Network Logs: a new record type')
p('Add a NetworkLog record with bytesIn, bytesOut, and interfaceName fields. Add a NetworkLogClassifier implementing RecordClassifier&lt;NetworkLog&gt; and a NetworkLogAggregator implementing Aggregator&lt;NetworkLog&gt;. Validate the three input keys and define the requested per-interface summary in the new classes. Modify only Main.createAnalyzer() to register a RecordProcessor named network with those collaborators, after the existing handlers. JsonResultWriter will create network.json automatically. Add classifier, aggregator, and mixed-input integration tests; neither Analyzer nor existing record logic needs changes.')
h('JSON Lines: a new input format')
p('Add JsonLinesParser implementing LineParser, using the existing Jackson dependency. Parse one JSON object per line, convert scalar values into the same string map, and return Optional.empty() for malformed objects, duplicate keys, or unsupported nested values. Classification still validates required fields. Replace the parser registration in Main.createAnalyzer(), or add a format option in Main if both input formats must be selectable. No classifier or aggregator changes are needed. Test numbers, quoted text, invalid JSON, and schema mismatches.')
h('CSV alongside JSON: a new output format')
p('Add CsvResultWriter implementing ResultWriter and register it alongside JsonResultWriter in Main.createAnalyzer(). Use one generic long-form schema, group,path,value, so nested summaries have a defined representation without changing aggregators. Encode object keys as JSON Pointer path segments (~ becomes ~0 and / becomes ~1); use array indices for user lists. Quote CSV fields containing commas, quotes, or newlines, doubling embedded quotes. Use explicit empty-container markers to preserve empty lists and objects, and write headers for empty summaries. JsonResultWriter continues producing JSON. Add escaping, flattening, empty-output, and dual-writer integration tests. If users need a format selector, only CLI parsing and registration in Main change.')
p('These extensions change composition at the entry point and add implementations of existing contracts. Their behavior belongs in new classes, leaving the existing parsing, classification, aggregation, and traversal logic intact.', 'SmallLocal')
h('Calculation and validation decisions')
p('Sensors use decimal arithmetic and population variance: (N * sum(x squared) - sum(x) squared) / N squared. The numerator is exact; division and square root use DECIMAL128. Final statistics round half-up to one decimal place, with integral values serialized without a decimal point. An even sensor median averages both central values. Access percentiles instead use nearest-rank index ceil(p*N/100)-1, computed with integer arithmetic.')
p('The parser validates the whole line, requires ts first, rejects duplicate keys, and allows unused empty quoted fields. Required classification values must be nonblank. Access durations accept signed integers because the assignment sets no lower bound. Empty record types produce {}. Exact medians and percentiles retain measurements in memory and sort each group at output, trading memory and sorting time for exact results. Device counts and denial counters retain only grouping state.')
p('Tests cover parsing, each classifier and aggregator, numerical edges, malformed lines, precedence, empty output, the sample file, CLI errors, writer failures, and injected strategies. File reads finish before output writing starts; output writes are sequential and are not an atomic transaction.', 'SmallLocal')
doc.build(story)
print(ROOT / 'design.pdf')
