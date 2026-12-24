package knowledge.schema;

import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.InvalidInputException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.schema.SchemaEditor.AttributeDraft;
import knowledge.schema.SchemaEditor.TypeDraft;
import org.junit.Test;
import static org.junit.Assert.*;



/** Usage, renaming and the schema editor that detects renames. */
public class SchemaEditorTest {

    private static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put((String)pairs[i], pairs[i+1]);
        }
        return values;
    }

    private static Evidence evidence(final String name, final String type, final Map<String, Object> values,
                                     final Instance... instances) {
        return new Evidence(new ImmutableFileBlob(name + ".jpg", new byte[]{1})).withId(name)
                .withType(type, values).withSnippet(new Snippet(Arrays.asList(instances)));
    }

    /** Two evidence: Paul (Catholic) born, Maria with a job. */
    private static List<Evidence> example() {
        return Arrays.asList(
                evidence("a", "ChurchRecord", values("parish", "St. Andrä", "page", "12"),
                        new Instance(1, "Person", values("forename", "Paul", "religion", "rk",
                                "birth", new Reference(2))),
                        new Instance(2, "Event", values("date", LocalDate.of(1820, 1, 2)))),
                evidence("b", null, values(),
                        new Instance(1, "Person", values("forename", "Maria", "occupation", new Reference(2))),
                        new Instance(2, "Occupation", values("name", "Magd"))));
    }

    private static Schema schema(final String evidenceTypes, final String objectTypes) {
        try {
            return Schema.parse(evidenceTypes, objectTypes);
        } catch(final SchemaException ex) {
            throw new AssertionError(ex);
        }
    }

    private static Map<String, String> map(final String... pairs) {
        final Map<String, String> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put(pairs[i], pairs[i+1]);
        }
        return map;
    }



    @Test
    public void usageCountsTypesAttributesAndValueTypes() {
        final Usage usage = Usage.ofObjects(example());
        assertEquals(Arrays.asList("Person", "Event", "Occupation"), usage.getTypes());
        assertEquals(2, usage.count("Person"));
        assertEquals(Arrays.asList("forename", "religion", "birth", "occupation"), usage.getAttributes("Person"));
        assertEquals(2, usage.count("Person", "forename"));
        assertEquals(1, usage.count("Person", "religion"));
        assertEquals("Text", usage.getValueType("Person", "forename"));
        assertEquals("Event", usage.getValueType("Person", "birth"));
        assertEquals("Date", usage.getValueType("Event", "date"));
        assertNull(usage.getValueType("Person", "unknown"));
        assertEquals(0, usage.count(null));

        final Usage evidenceUsage = Usage.ofEvidence(example());
        assertEquals(Collections.singletonList("ChurchRecord"), evidenceUsage.getTypes());
        assertEquals(1, evidenceUsage.count("ChurchRecord", "page"));
    }



    @Test
    public void renamingRenamesObjectsAndKeepsTheRest() {
        final Renaming renaming = new Renaming(map("Occupation", "Profession"),
                Collections.singletonMap("Person", map("religion", "confession", "forename", "forename")));
        assertEquals(Arrays.asList("type Occupation → Profession", "Person.religion → confession"),
                renaming.describe());
        final List<Evidence> evidence = example();
        assertEquals(2, renaming.countObjects(evidence));

        final Snippet a = renaming.apply(evidence.get(0).getSnippet());
        assertEquals("rk", a.getInstance(1).get("confession"));
        assertNull(a.getInstance(1).get("religion"));
        assertSame(evidence.get(0).getSnippet().getInstance(2), a.getInstance(2));
        final Snippet b = renaming.apply(evidence.get(1).getSnippet());
        assertEquals("Profession", b.getInstance(2).getType());
        assertSame("references stay", evidence.get(1).getSnippet().getInstance(1), b.getInstance(1));
        assertSame(Snippet.EMPTY, renaming.apply(Snippet.EMPTY));
    }

    @Test
    public void renamingSwapsAttributes() {
        final Renaming swap = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", map("forename", "religion", "religion", "forename")));
        final Instance swapped = swap.apply(example().get(0).getSnippet().getInstance(1));
        assertEquals("rk", swapped.get("forename"));
        assertEquals("Paul", swapped.get("religion"));
        assertTrue(swap.getObjectClashes(example()).isEmpty());
    }

    @Test
    public void renamingFindsClashes() {
        final Renaming clash = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", map("religion", "forename")));
        assertEquals(Collections.singletonList("a.jpg: #1 Person"), clash.getObjectClashes(example()));
        try {
            clash.apply(example().get(0).getSnippet());
            fail();
        } catch(final IllegalArgumentException expected) {
        }
        final Renaming evidenceClash = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("ChurchRecord", map("page", "parish")));
        assertEquals(Collections.singletonList("a.jpg: ChurchRecord"), evidenceClash.getEvidenceClashes(example()));
    }

    @Test
    public void schemaChangeRenamesEvidenceAndObjects() {
        final SchemaChange change = new SchemaChange(schema("type Record { Text parish, Text folio }", ""),
                new Renaming(map("ChurchRecord", "Record"),
                        Collections.singletonMap("ChurchRecord", map("page", "folio"))),
                new Renaming(map("Event", "Happening"), Collections.<String, Map<String, String>>emptyMap()));
        final List<Evidence> evidence = example();
        final List<Evidence> renamed = change.rename(evidence);
        assertEquals("Record", renamed.get(0).getType());
        assertEquals(values("parish", "St. Andrä", "folio", "12"), renamed.get(0).getValues());
        assertEquals("Happening", renamed.get(0).getSnippet().getInstance(2).getType());
        assertSame("nothing renamed in it", evidence.get(1), renamed.get(1));
        assertEquals(Arrays.asList(
                "In 1 evidence: type ChurchRecord → Record, ChurchRecord.page → folio",
                "In 1 object: type Event → Happening"), change.describe(evidence));
        assertFalse(change.changesNothing(schema("", "")));
    }

    @Test
    public void schemaWritesTypesAsText() throws SchemaException {
        final Schema schema = Schema.of(
                Collections.singletonList(new Type("Record", Arrays.asList(
                        new Attribute("parish", "Text", true), new Attribute("date", "Date", false)))),
                Arrays.asList(new Type("Person", Collections.singletonList(new Attribute("birth", "Event", false))),
                        new Type("Event", Collections.<Attribute>emptyList())));
        assertEquals("type Record { Text! parish, Date date }\n", schema.getEvidenceTypesText());
        assertEquals("type Person { Event birth }\ntype Event { }\n", schema.getObjectTypesText());
        final List<Attribute> many = new ArrayList<>();
        for(int i=0; i<8; ++i) {
            many.add(new Attribute("attribute" + i, "Text", false));
        }
        final String text = Schema.write(Collections.singletonList(new Type("Long", many)));
        assertTrue(text, text.startsWith("type Long {\n    Text attribute0,\n    Text attribute1,"));
        assertEquals(Schema.parse("", text).getObjectTypes(), Collections.singletonList(new Type("Long", many)));
    }



    @Test
    public void editorKeepsTheSchemaAsWrittenWhenNothingChanged() throws InvalidInputException {
        final Schema schema = schema("type ChurchRecord { Text! parish /* the parish */ }",
                "type Person {\n  Text forename,\n  Event birth\n}\ntype Event { Date date }");
        final SchemaEditor editor = new SchemaEditor(schema, example());
        assertFalse(editor.isDirty());
        final SchemaChange change = editor.get();
        assertSame(schema, change.getSchema());
        assertTrue(change.changesNothing(schema));
    }

    @Test
    public void editorDetectsRenames() throws InvalidInputException {
        final Schema schema = schema("type ChurchRecord { Text! parish, Text page }",
                "type Person { Text forename, Text religion, Event birth } type Event { Date date }");
        final SchemaEditor editor = new SchemaEditor(schema, example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("religion").name = "confession";
        editor.draft(false, "Event").name = "Happening";
        editor.draft(true, "ChurchRecord").attribute("page").name = "folio";
        assertTrue(editor.isDirty());

        final SchemaChange change = editor.get();
        assertEquals("type ChurchRecord { Text! parish, Text folio }\n",
                change.getSchema().getEvidenceTypesText());
        assertEquals("type Person { Text forename, Text confession, Happening birth }\n"
                + "type Happening { Date date }\n", change.getSchema().getObjectTypesText());
        assertEquals(Arrays.asList("type Event → Happening", "Person.religion → confession"),
                change.getObjectTypes().describe());
        assertEquals(Collections.singletonList("ChurchRecord.page → folio"), change.getEvidenceTypes().describe());

        final List<Evidence> renamed = change.rename(example());
        assertEquals("rk", renamed.get(0).getSnippet().getInstance(1).get("confession"));
        assertEquals("Happening", renamed.get(0).getSnippet().getInstance(2).getType());
        assertEquals("12", renamed.get(0).getValues().get("folio"));
        assertTrue(SchemaMigration.check(change.getSchema(), renamed).isEmpty());
    }

    @Test
    public void editorSwapsNamesAndAddsNewOnesWithoutRenaming() throws InvalidInputException {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename, Text religion }"),
                example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("forename").name = "religion";
        person.attribute("religion").name = "forename";
        person.attributes.add(new AttributeDraft(null, "nickname", Primitive.TEXT, false));
        editor.add(false, new TypeDraft(null, "Location"));

        final SchemaChange change = editor.get();
        assertEquals("type Person { Text religion, Text forename, Text nickname }\ntype Location { }\n",
                change.getSchema().getObjectTypesText());
        final Instance paul = change.rename(example()).get(0).getSnippet().getInstance(1);
        assertEquals("Paul", paul.get("religion"));
        assertEquals("rk", paul.get("forename"));
    }

    @Test
    public void editorRefusesInvalidNamesAndClashes() {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename, Text religion }"),
                example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("religion").name = "forename";
        try {
            editor.get();
            fail("two attributes forename");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("two attributes forename"));
        }
        person.attribute("religion").name = "2nd";
        try {
            editor.get();
            fail("not a name");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("is no name"));
        }

        //the objects have an attribute named like the new name already
        final SchemaEditor clashing = new SchemaEditor(schema("", "type Person { Text religion }"), example());
        clashing.draft(false, "Person").attribute("religion").name = "forename";
        try {
            clashing.get();
            fail("Paul would have forename twice");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("a.jpg: #1 Person"));
        }
    }

    @Test
    public void editorAddsWhatObjectsUse() throws InvalidInputException {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename }"), example());
        final SchemaEditor.Addition addition = editor.fromUsage();
        final String message = addition.describe();
        assertTrue(message, message.contains("New types:\n• Event: date (date)\n"
                + "• Occupation: name"));
        assertTrue(message, message.contains("New attributes:\n"
                + "• Person: religion, birth → Event, occupation → Occupation"));
        assertFalse("nothing added yet", editor.isDirty());
        editor.apply(addition);
        final SchemaChange change = editor.get();
        assertEquals("type Person { Text forename, Text religion, Event birth, Occupation occupation }\n"
                + "type Event { Date date }\ntype Occupation { Text name }\n",
                change.getSchema().getObjectTypesText());
        assertTrue("nothing renamed", change.getObjectTypes().isEmpty());
        assertTrue(editor.fromUsage().isEmpty());
    }

    @Test
    public void importReplacesTheTypesAndRenamesNothing() throws InvalidInputException, SchemaException {
        final SchemaEditor editor = new SchemaEditor(schema("type ChurchRecord { Text! parish }",
                "type Person { Text forename, Text religion }"), example());
        editor.draft(false, "Person").attribute("religion").name = "confession";

        final Schema imported = Schema.parseText("evidence type ChurchRecord { Text! page }\n"
                + "type Person { Text religion, Place home } type Place { }");
        editor.replace(imported);
        assertTrue(editor.isDirty());
        final SchemaChange change = editor.get();
        assertEquals(imported, change.getSchema());
        assertTrue(change.getObjectTypes().isEmpty());
        assertTrue(change.getEvidenceTypes().isEmpty());
        assertEquals("evidence as it was", example().get(0).getValues(), change.rename(example()).get(0).getValues());

        //renaming goes on from the names of the file
        editor.draft(false, "Person").attribute("religion").name = "confession";
        assertEquals(Collections.singletonList("Person.religion → confession"),
                editor.get().getObjectTypes().describe());
    }

    @Test
    public void importIntoANewDatabase() throws InvalidInputException, SchemaException {
        final SchemaEditor editor = new SchemaEditor(Schema.EMPTY, Collections.<Evidence>emptyList());
        assertFalse(editor.isDirty());
        assertEquals(Schema.EMPTY, editor.get().getSchema());
        final Schema imported = Schema.parseText("evidence type Letter { Date written }\ntype Person { }");
        editor.replace(imported);
        assertEquals(imported, editor.get().getSchema());
        editor.replace(Schema.EMPTY);
        assertFalse(editor.isDirty());
    }
}
