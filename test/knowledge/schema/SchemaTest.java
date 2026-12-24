package knowledge.schema;

import betterswing.blobs.ImmutableFileBlob;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.graph.Decision;
import knowledge.graph.Merger;
import org.junit.Test;
import static org.junit.Assert.*;



public class SchemaTest {

    private static SchemaException parseError(final String objectText) {
        return parseError("", objectText);
    }

    private static SchemaException parseError(final String evidenceText, final String objectText) {
        try {
            Schema.parse(evidenceText, objectText);
        } catch(final SchemaException ex) {
            return ex;
        }
        fail("Expected a SchemaException for: " + evidenceText + " / " + objectText);
        return null;
    }

    static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put((String)pairs[i], pairs[i+1]);
        }
        return map;
    }

    private static Evidence evidence(final String name) {
        return new Evidence(new ImmutableFileBlob(name, new byte[0]));
    }



    @Test
    public void genealogySchemaFile() throws IOException, SchemaException {
        final Schema schema = SchemaFiles.read(new File("schemas/Genealogy.schema"));
        assertEquals("[Location, Event, Person, Marriage]", names(schema.getObjectTypes()).toString());
        final Type person = schema.getObjectType("Person");
        assertEquals("Person: forename, middlename, surname, birth → Event, death → Event,"
                + " father → Person, mother → Person", person.describe());
        assertEquals("Person", person.getAttribute("father").getValueType());
        assertFalse(person.getAttribute("forename").isReference());
        assertFalse(person.getAttribute("forename").isRequired());
        assertEquals(Primitive.TEXT, person.getAttribute("forename").getPrimitive());
        assertTrue(person.getAttribute("birth").isReference());
        assertNull(person.getAttribute("birth").getPrimitive());
        assertEquals(Primitive.DATE, schema.getObjectType("Event").getAttribute("timestamp").getPrimitive());
        assertEquals("Marriage: event → Event, groom → Person, bride → Person",
                schema.getObjectType("Marriage").describe());

        assertEquals("[MatriculaOnline]", names(schema.getEvidenceTypes()).toString());
        assertEquals("MatriculaOnline: url*", schema.getEvidenceType("MatriculaOnline").describe());
        assertNull("separate from the object types", schema.getObjectType("MatriculaOnline"));
        assertNull(schema.getEvidenceType(null));
    }

    @Test
    public void grampsSchemaFileHasAllOfGenealogy() throws IOException, SchemaException {
        final Schema gramps = SchemaFiles.read(new File("schemas/Gramps.schema"));
        final Schema genealogy = SchemaFiles.read(new File("schemas/Genealogy.schema"));
        for(final Type type : genealogy.getObjectTypes()) {
            for(final Attribute attribute : type.getAttributes()) {
                assertEquals(type.getName(), attribute,
                        gramps.getObjectType(type.getName()).getAttribute(attribute.getName()));
            }
        }
        assertEquals(genealogy.getEvidenceType("MatriculaOnline"), gramps.getEvidenceType("MatriculaOnline"));
        assertEquals(gramps, Schema.parseText(gramps.toText()));
    }

    /**
     * Objects agreeing on a text or date are merged with all they refer to:
     * only persons may have such values and refer to persons, else e.g. all
     * weavers with compatible names would be one.
     */
    @Test
    public void grampsSchemaFileNeverMixesUpPersons() throws IOException, SchemaException {
        final Schema gramps = SchemaFiles.read(new File("schemas/Gramps.schema"));
        for(final Type type : gramps.getObjectTypes()) {
            final boolean values = type.getAttributes().stream().anyMatch(attribute -> !attribute.isReference());
            assertTrue(type.toString(), type.getName().equals("Person") || !values
                    || !refersTo("Person", type, gramps, new HashSet<>()));
        }

        final List<Evidence> evidence = new ArrayList<>();
        for(final Map<String, Object> name : Arrays.asList(values("forename", "Paul"), values("surname", "Moser"))) {
            evidence.add(evidence("census " + name).withId(name.toString()).withSnippet(new Snippet(Arrays.asList(
                    new Instance(1, "Person", name),
                    new Instance(2, "Occupation", values("person", new Reference(1), "trade", new Reference(3),
                            "event", new Reference(4))),
                    new Instance(3, "Trade", values("name", "Weber")),
                    new Instance(4, "Event", values("timestamp", LocalDate.of(1880, 12, 31), "location", new Reference(5))),
                    new Instance(5, "Location", values("name", "Leibnitz", "kind", "town", "partOf", new Reference(6))),
                    new Instance(6, "Location", values("name", "Steiermark", "kind", "country")),
                    new Instance(7, "Residence", values("person", new Reference(1), "location", new Reference(5),
                            "event", new Reference(4)))))));
        }
        final Map<String, Integer> counts = new TreeMap<>();
        Merger.merge(gramps, evidence, Collections.<Decision>emptyList()).getEntities()
                .forEach(entity -> counts.merge(entity.getType(), 1, Integer::sum));
        assertEquals("{Event=1, Location=2, Occupation=2, Person=2, Residence=2, Trade=1}", counts.toString());
    }

    /** An approximate date or a cause of death many share doesn't make their events one. */
    @Test
    public void grampsSchemaFileKeepsEventsApart() throws IOException, SchemaException {
        final Schema gramps = SchemaFiles.read(new File("schemas/Gramps.schema"));
        for(final Attribute attribute : gramps.getObjectType("Event").getAttributes()) {
            assertNotEquals(attribute.toString(), Primitive.TEXT, attribute.getPrimitive());
        }

        final List<Evidence> evidence = new ArrayList<>();
        int year = 1850;
        for(final String forename : Arrays.asList("Paul", "Anna")) {
            final Map<String, Object> person = values("forename", forename, "surname", "Huber", "birth", new Reference(2));
            evidence.add(evidence("census " + forename).withId("census " + forename).withSnippet(new Snippet(Arrays.asList(
                    new Instance(1, "Person", person),
                    new Instance(2, "Event", values("period", new Reference(3))),
                    new Instance(3, "Period", values("name", "about 1850"))))));
            evidence.add(evidence("register " + forename).withId("register " + forename).withSnippet(new Snippet(Arrays.asList(
                    new Instance(1, "Person", person),
                    new Instance(2, "Event", values("timestamp", LocalDate.of(year++, 3, 3)))))));
        }
        final Map<String, Integer> counts = new TreeMap<>();
        Merger.merge(gramps, evidence, Collections.<Decision>emptyList()).getEntities()
                .forEach(entity -> counts.merge(entity.getType(), 1, Integer::sum));
        assertEquals("{Event=2, Period=1, Person=2}", counts.toString());
    }

    private static boolean refersTo(final String target, final Type from, final Schema schema, final Set<String> seen) {
        for(final Attribute attribute : from.getAttributes()) {
            if(attribute.isReference() && (attribute.getValueType().equals(target)
                    || seen.add(attribute.getValueType())
                    && refersTo(target, schema.getObjectType(attribute.getValueType()), schema, seen))) {
                return true;
            }
        }
        return false;
    }

    private static List<String> names(final List<Type> types) {
        final List<String> names = new ArrayList<>();
        types.forEach(type -> names.add(type.getName()));
        return names;
    }

    @Test
    public void exportedFilesAreImportedTheSame() throws IOException, SchemaException {
        final Schema schema = Schema.of(
                Schema.parse("type Letter { Text! sender, Date written } type Person { Text name }", "").getEvidenceTypes(),
                Schema.parse("type Person { Text größe, Person father } type evidence { Text type }").getObjectTypes());
        assertEquals("evidence type Letter { Text! sender, Date written }\n"
                + "evidence type Person { Text name }\n\n"
                + "type Person { Text größe, Person father }\n"
                + "type evidence { Text type }\n", schema.toText());
        final File file = File.createTempFile("types", ".schema");
        try {
            SchemaFiles.write(file, schema);
            assertEquals(schema, SchemaFiles.read(file));
            //as Windows' editor may save it
            Files.write(file.toPath(), ("\uFEFF" + schema.toText().replace("\n", "\r\n")).getBytes(StandardCharsets.UTF_8));
            assertEquals(schema, SchemaFiles.read(file));
        } finally {
            Files.delete(file.toPath());
        }

        final Schema genealogy = SchemaFiles.read(new File("schemas/Genealogy.schema"));
        assertEquals(genealogy, Schema.parseText(genealogy.toText()));
        assertEquals("", Schema.EMPTY.toText());
        assertTrue(Schema.parseText("// nothing").isEmpty());
        assertEquals(Schema.EMPTY, Schema.parseText(""));
    }

    @Test
    public void bothKindsInAnyOrder() throws SchemaException {
        final Schema schema = Schema.parseText("type A { B b } evidence type A { Text! x } type B { } evidence\ntype C { }");
        assertEquals("[A, B]", names(schema.getObjectTypes()).toString());
        assertEquals("[A, C]", names(schema.getEvidenceTypes()).toString());
    }

    @Test
    public void errorsInSchemaFilesHaveTheirPosition() {
        final Map<String, String> errors = new LinkedHashMap<>();
        errors.put("type A { }\nevidence type B { Txt x }", "Line 2, column 19: Unknown value type 'Txt'");
        errors.put("evidence type B { Text! x }\ntype A { Txt x }", "Line 2, column 10: Unknown value type 'Txt'");
        errors.put("type A { Text! x }", "Line 1, column 14: Attributes of object types can't be required");
        errors.put("type A { B b }\nevidence type B { }", "Line 1, column 10: Unknown value type 'B'");
        errors.put("evidence type B { }\nevidence type B { }", "Line 2, column 15: Type 'B' is defined twice");
        errors.put("evidence B { }", "Line 1, column 10: Expected 'type' but found 'B'");
        errors.put("PK\u0003", "Line 1, column 1: Expected 'type' but found 'PK");
        errors.forEach((text, message) -> {
            try {
                Schema.parseText(text);
                fail(text);
            } catch(final SchemaException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().startsWith(message));
            }
        });
        assertTrue("only in files", parseError("evidence type B { }", "").getMessage().contains("Expected 'type'"));
    }

    @Test
    public void evidenceTypesWithRequiredAttributes() throws SchemaException {
        final Schema schema = Schema.parse(
                "type Letter { Text! sender Date ! written; Text place }",
                "type Person { Text name }");
        final Type letter = schema.getEvidenceType("Letter");
        assertEquals(1, schema.getEvidenceTypes().size());
        assertTrue(letter.getAttribute("sender").isRequired());
        assertTrue(letter.getAttribute("written").isRequired());
        assertEquals(Primitive.DATE, letter.getAttribute("written").getPrimitive());
        assertFalse(letter.getAttribute("place").isRequired());
        assertEquals("type Letter { Text! sender, Date! written, Text place }", letter.toString());
        assertEquals("sender*", letter.getAttribute("sender").describe());
        assertNotEquals(new Attribute("x", "Text", true), new Attribute("x", "Text"));
        //both texts are kept as written
        assertEquals("type Person { Text name }", schema.getObjectTypesText());
        assertNotEquals(schema, Schema.parse("", "type Person { Text name }"));
        assertEquals(schema, Schema.parse(schema.getEvidenceTypesText(), schema.getObjectTypesText()));
        assertEquals(Collections.singletonList(letter.getAttribute("written")),
                letter.getMissing(values("sender", "Maria", "place", " ")));
    }

    @Test
    public void evidenceTypeErrors() {
        assertTrue(parseError("type A { Text! x }").getMessage().contains("can't be required"));
        final SchemaException reference = parseError("type A { Person p } type Person { }", "");
        assertTrue(reference.getMessage(), reference.getMessage().contains("evidence types are Text or Date"));
        assertEquals(10, reference.getColumn());
        final SchemaException nameless = parseError("type A { Text! }", "");
        assertTrue(nameless.getMessage(), nameless.getMessage().contains("an attribute name"));
    }

    @Test
    public void evidenceKeepsItsValuesWhateverTheTypes() throws SchemaException {
        final Schema schema = Schema.parse("type Letter { Text! sender, Date written }", "");
        final Evidence letter = evidence("l.png").withType("Letter",
                values("place", "Graz", "written", "1890", "sender", "Maria"));
        final Evidence will = evidence("w.png").withType("Will", values("testator", "Paul"));
        final Evidence plain = evidence("p.png");
        final List<Evidence> evidence = Arrays.asList(letter, will, plain);

        final List<String> problems = SchemaMigration.check(schema, evidence);
        assertEquals(problems.toString(), 1, problems.size()); //Will is gone
        assertTrue(problems.get(0), problems.get(0).contains("Will"));
        final List<Evidence> fitted = SchemaMigration.apply(schema, evidence);
        assertEquals("Letter", fitted.get(0).getType());
        assertEquals("the type's in its order, then its own; text stays text",
                Arrays.asList("sender", "written", "place"), new ArrayList<>(fitted.get(0).getValues().keySet()));
        assertEquals(letter.getValues(), fitted.get(0).getValues());
        assertNull(fitted.get(1).getType());
        assertEquals("its own now", will.getValues(), fitted.get(1).getValues());
        assertSame(plain, fitted.get(2));
        assertTrue(SchemaMigration.check(schema, fitted).isEmpty());

        //in the type's order
        final Evidence dated = evidence("d.png").withType("Letter",
                values("written", LocalDate.of(1890, 1, 2), "sender", "Maria"));
        final Evidence ordered = SchemaMigration.conform(schema, dated, null);
        assertEquals(Arrays.asList("sender", "written"), new ArrayList<>(ordered.getValues().keySet()));
        assertSame(ordered, SchemaMigration.conform(schema, ordered, null));

        //missing required values can't be made up: reported, not dropped
        final Evidence unsigned = letter.withType("Letter", values("sender", "  "));
        assertTrue(SchemaMigration.check(schema, Collections.singletonList(unsigned)).isEmpty());
        assertEquals(1, SchemaMigration.incomplete(schema, Collections.singletonList(unsigned)).size());
        assertEquals("sender", SchemaMigration.missing(schema, unsigned).get(0).getName());
        assertTrue(SchemaMigration.missing(schema, fitted.get(0)).isEmpty());
        assertTrue(SchemaMigration.missing(schema, plain).isEmpty());
    }

    @Test
    public void evidenceValuesAreTextOrDates() {
        assertEquals("without a type too", values("page", "12"),
                evidence("e.png").withType(null, values("page", "12")).getValues());
        try {
            evidence("e.png").withType("Letter", values("sender", new Reference(1)));
            fail("evidence values are text or dates");
        } catch(final IllegalArgumentException ex) {
            //expected
        }
        assertEquals(values("page", "12"),
                evidence("e.png").withType("Letter", values("page", "12", "book", null)).getValues());
    }

    @Test
    public void separatorsOptionalCommentsAndSelfReferences() throws SchemaException {
        final Schema schema = Schema.parse(
                "/* block\n comment */ type Person { // line comment\n"
                + "  Text forename; Text surname\n"
                + "  Person father, Person mother,\n"
                + "}\n"
                + "type Empty {}");
        assertEquals(4, schema.getObjectType("Person").getAttributes().size());
        assertEquals("Person", schema.getObjectType("Person").getAttribute("father").getValueType());
        assertTrue(schema.getObjectType("Empty").getAttributes().isEmpty());
        assertEquals("Empty: no attributes", schema.getObjectType("Empty").describe());
    }

    @Test
    public void typesMayBeUsedBeforeDefinition() throws SchemaException {
        final Schema schema = Schema.parse("type Person { Event birth } type Event { Date timestamp }");
        assertEquals("Event", schema.getObjectType("Person").getAttribute("birth").getValueType());
    }

    @Test
    public void keywordNamesAnAttribute() throws SchemaException {
        final Schema schema = Schema.parse("type Event { Text type, Date timestamp }");
        assertEquals(Primitive.TEXT, schema.getObjectType("Event").getAttribute("type").getPrimitive());
    }

    @Test
    public void emptySchema() throws SchemaException {
        assertTrue(Schema.parse("  // nothing\n").getObjectTypes().isEmpty());
        assertTrue(Schema.parse("", "").getEvidenceTypes().isEmpty());
    }

    @Test
    public void unknownValueTypeHasPosition() {
        final SchemaException ex = parseError("type Person {\n  Txt name\n}");
        assertEquals(2, ex.getLine());
        assertEquals(3, ex.getColumn());
        assertTrue(ex.getMessage(), ex.getMessage().contains("Unknown value type 'Txt'"));
    }

    @Test
    public void errors() {
        assertTrue(parseError("type A { } type A { }").getMessage().contains("defined twice"));
        assertTrue(parseError("type A { Text x, Date x }").getMessage().contains("defined twice"));
        assertTrue(parseError("type Text { }").getMessage().contains("reserved"));
        assertTrue(parseError("type type { }").getMessage().contains("reserved"));
        assertTrue(parseError("type A { Text x").getMessage().contains("the end"));
        assertTrue(parseError("type A { Text }").getMessage().contains("an attribute name"));
        assertTrue(parseError("type A { Text x } type B {").getMessage().contains("'}'"));
        assertTrue(parseError("type A { Text x type B { }").getMessage().contains("found 'type'"));
        assertTrue(parseError("class A { }").getMessage().contains("Expected 'type'"));
        assertTrue(parseError("type A { Text x = 1 }").getMessage().contains("Unexpected character"));
        assertTrue(parseError("/* open").getMessage().contains("Unterminated"));
    }

    @Test
    public void objectTypesNeverChangeObjects() throws SchemaException {
        final Schema schema = Schema.parse(
                "type Person { Text forename, Event birth } type Event { Date timestamp }");
        final Map<String, Object> person = new HashMap<>();
        person.put("forename", "Paul");
        person.put("surname", "Huber");             //not in the type
        person.put("birth", new Reference(2));
        final Map<String, Object> event = new HashMap<>();
        event.put("timestamp", "about 2000");       //another value type than the type's
        event.put("place", new Reference(3));
        final Evidence evidence = evidence("e.png").withSnippet(new Snippet(Arrays.asList(
                new Instance(1, "Person", person),
                new Instance(2, "Event", event),
                new Instance(3, "Place"))));        //not in the schema

        assertTrue(SchemaMigration.check(schema, Collections.singletonList(evidence)).isEmpty());
        assertSame(evidence, SchemaMigration.apply(schema, Collections.singletonList(evidence)).get(0));
    }

    @Test
    public void typeOrderFirst() throws SchemaException {
        final Schema schema = Schema.parse("type Person { Text forename, Text surname, Event birth }"
                + " type Event { Date timestamp }");
        assertEquals(Arrays.asList("forename", "surname", "religion", "godfather"),
                schema.inTypeOrder("Person", Arrays.asList("religion", "surname", "godfather", "forename")));
        assertEquals(Arrays.asList("b", "a"), schema.inTypeOrder("Place", Arrays.asList("b", "a")));
    }

    @Test
    public void names() {
        for(final String name : new String[]{"Person", "birthPlace", "_x", "Straße", "a1"}) {
            assertTrue(name, Schema.isTypeName(name));
            assertTrue(name, Schema.isAttributeName(name));
        }
        for(final String name : new String[]{null, "", "1a", "birth place", "a-b"}) {
            assertFalse(name, Schema.isTypeName(name));
            assertFalse(name, Schema.isAttributeName(name));
        }
        for(final String name : new String[]{"Text", "Date", "type"}) {
            assertFalse(name, Schema.isTypeName(name));
            assertTrue(name, Schema.isAttributeName(name));
        }
    }

    @Test
    public void primitives() {
        assertEquals(Primitive.TEXT, Primitive.of("Text"));
        assertNull(Primitive.of("String"));
        assertEquals(Primitive.DATE, Primitive.ofValue(LocalDate.of(1900, 1, 1)));
        assertNull(Primitive.ofValue(new Reference(1)));
        assertTrue(new Attribute("d", "Date").accepts(LocalDate.of(1900, 1, 1)));
        assertFalse(new Attribute("d", "Date").accepts("1900"));
        assertTrue(new Attribute("p", "Person").accepts(new Reference(1)));
    }
}
