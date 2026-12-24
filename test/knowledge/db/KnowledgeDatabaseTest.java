package knowledge.db;

import betterswing.blobs.ImmutableBlob;
import betterswing.blobs.ImmutableFileBlob;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import knowledge.evidence.Evidence;
import knowledge.evidence.Image;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.graph.Decision;
import knowledge.graph.InstanceKey;
import knowledge.ink.Bitmap;
import knowledge.ink.Ink;
import knowledge.schema.Schema;
import knowledge.schema.SchemaException;
import knowledge.schema.SchemaMigration;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;



public class KnowledgeDatabaseTest {

    private static final AtomicInteger DATABASES = new AtomicInteger();
    private static final List<Decision> NONE = Collections.emptyList();

    private Connection connection;
    private KnowledgeDatabase database;



    static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put((String)pairs[i], pairs[i+1]);
        }
        return map;
    }

    /** Paul, born 01.01.2000 in Graz; objects deliberately not in id order. */
    static Evidence certificate() {
        return new Evidence(new ImmutableFileBlob("Geburtsurkunde.jpg", new byte[]{1, 2, 3}))
                .withSnippet(new Snippet(Arrays.asList(
                        new Instance(3, "Person", values("forename", "Paul", "surname", "Huber",
                                "birth", new Reference(1))),
                        new Instance(1, "Event", values("timestamp", LocalDate.of(2000, 1, 1),
                                "location", new Reference(7))),
                        new Instance(7, "Location", values("name", "Graz")))));
    }

    private void execute(final String sql) throws SQLException {
        try(final Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private int count(final String table) throws SQLException {
        try(final Statement statement = connection.createStatement();
            final ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getInt(1);
        }
    }

    @Before
    public void setUp() throws SQLException {
        connection = DriverManager.getConnection(
                "jdbc:hsqldb:mem:knowledge" + DATABASES.incrementAndGet(), "SA", "");
        database = new KnowledgeDatabase(connection, "test");
    }

    @After
    public void tearDown() throws SQLException {
        if(!connection.isClosed()) {
            execute("SHUTDOWN");
            connection.close();
        }
    }



    static Evidence churchRecord() {
        return certificate().withType("ChurchRecord", values(
                "page", "12", "repository", "Diözesanarchiv Graz", "parish", "St. Andrä"));
    }

    /** Stores a schema with ChurchRecord evidence. */
    private void withChurchRecords() throws SQLException {
        try {
            database.replaceSchema(Schema.parse("type ChurchRecord { Text! repository, Text! parish, "
                    + "Text book, Text! page, Text entry }", "type Person { Text forename }"),
                    Collections.<Evidence>emptyList(), Collections.<Evidence>emptyList(), NONE);
        } catch(final SchemaException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    public void typeAndValuesRoundTrip() throws SQLException {
        withChurchRecords();
        final Evidence church = database.insert(churchRecord(), 0);
        final Evidence plain = database.insert(certificate(), 1);
        assertEquals("ChurchRecord", church.getType());
        assertEquals(churchRecord().getValues(), church.getValues());
        assertEquals(Arrays.asList(church, plain), database.load().getEvidence());
        assertEquals(3, count("evidence_value"));
        assertEquals("in attribute order", Arrays.asList("repository", "parish", "page"), new ArrayList<>(
                database.load().getEvidence().get(0).getValues().keySet()));

        final Evidence changed = church.withType("ChurchRecord", values(
                "repository", "Diözesanarchiv Graz", "parish", "St. Andrä", "page", "13", "entry", "4"));
        database.update(church, changed, NONE);
        assertEquals(changed, database.load().getEvidence().get(0));
        assertEquals(4, count("evidence_value"));

        final Evidence untyped = changed.withType(null, Collections.emptyMap());
        database.update(changed, untyped, NONE);
        assertNull(database.load().getEvidence().get(0).getType());
        assertEquals(0, count("evidence_value"));
        assertEquals("objects untouched", 3, database.load().getEvidence().get(0).getSnippet().size());

        database.remove(Collections.singletonList(plain), Collections.singletonList(changed));
        database.update(untyped, changed, NONE);
        database.remove(Collections.singletonList(changed), Collections.<Evidence>emptyList());
        assertEquals("gone with their evidence", 0, count("evidence_value"));
    }

    @Test
    public void datesAndSchemaChanges() throws SQLException, SchemaException {
        withChurchRecords();
        final Evidence church = database.insert(churchRecord(), 0);
        final Schema schema = Schema.parse("type Letter { Text! sender, Date written }",
                "type Person { Text surname }");
        final List<Evidence> old = database.load().getEvidence();
        final List<Evidence> migrated = SchemaMigration.apply(schema, old);
        assertNull("ChurchRecord is gone", migrated.get(0).getType());
        database.replaceSchema(schema, old, migrated, NONE);
        assertEquals("its values stay", 3, count("evidence_value"));

        final Evidence letter = database.insert(certificate().withType("Letter",
                values("sender", "Maria", "written", LocalDate.of(1890, 5, 3))), 1);
        final KnowledgeDatabase.Content content = database.load();
        assertEquals(schema, content.getSchema());
        assertEquals(Arrays.asList(church.withType(null, church.getValues()), letter), content.getEvidence());
        assertEquals(LocalDate.of(1890, 5, 3), content.getEvidence().get(1).getValues().get("written"));
        assertTrue(content.getWarnings().isEmpty());
    }

    @Test
    public void evidenceHasValuesItsTypeHasntGot() throws SQLException {
        withChurchRecords();
        final Map<String, Object> own = new LinkedHashMap<>(churchRecord().getValues());
        own.put("archive", "Graz");
        final Evidence stored = database.insert(churchRecord().withType("ChurchRecord", own), 0);
        KnowledgeDatabase.Content content = database.load();
        assertEquals(stored, content.getEvidence().get(0));
        assertEquals("its own after the type's", Arrays.asList("repository", "parish", "page", "archive"),
                new ArrayList<>(content.getEvidence().get(0).getValues().keySet()));
        assertTrue(content.getWarnings().isEmpty());

        execute("UPDATE evidence SET type_name = 'Will' WHERE id = " + stored.getId());
        content = database.load();
        assertNull("the schema hasn't got Will", content.getEvidence().get(0).getType());
        assertEquals(own, content.getEvidence().get(0).getValues());
        assertEquals(content.getWarnings().toString(), 1, content.getWarnings().size());

        final Evidence untyped = stored.withType(null, values("note", "torn"));
        database.update(stored, untyped, NONE);
        content = database.load();
        assertEquals("without a type too", untyped, content.getEvidence().get(0));
        assertTrue(content.getWarnings().isEmpty());
        assertEquals(1, count("evidence_value"));
    }

    @Test
    public void itsOwnValuesHaveAnOrder() throws SQLException {
        final Map<String, Object> own = values("signature", "7", "archive", "Graz", "note", "torn",
                "condition", "good", "photographer", "Maria", "volume", "2");
        database.insert(certificate().withType(null, own), 0);
        assertEquals("not a random one", new ArrayList<>(new java.util.TreeSet<>(own.keySet())),
                new ArrayList<>(database.load().getEvidence().get(0).getValues().keySet()));
    }

    @Test
    public void earlyDatesAreStoredAsEntered() throws SQLException {
        for(final LocalDate date : Arrays.asList(LocalDate.of(1000, 2, 28), LocalDate.of(1580, 3, 5),
                LocalDate.of(1582, 10, 4), LocalDate.of(1582, 10, 15), LocalDate.of(1820, 1, 2))) {
            final Evidence stored = database.insert(certificate().withType(null, values("written", date))
                    .withSnippet(new Snippet(Collections.singletonList(
                            new Instance(1, "Event", values("timestamp", date))))), 0);
            final Evidence loaded = database.load().getEvidence().get(0);
            assertEquals(date, loaded.getValues().get("written"));
            assertEquals(date, loaded.getSnippet().getInstance(1).get("timestamp"));
            database.remove(Collections.singletonList(stored), Collections.<Evidence>emptyList());
        }
    }

    @Test
    public void newDatabaseHasNoTypes() throws SQLException {
        final KnowledgeDatabase.Content content = database.load();
        assertEquals(Schema.EMPTY, content.getSchema());
        assertTrue(content.getSchema().isEmpty());
        assertTrue(content.getEvidence().isEmpty());
        assertTrue(content.getWarnings().isEmpty());
        assertEquals(1, count("knowledge_schema"));
    }

    @Test
    public void reopeningKeepsEverything() throws SQLException, IOException {
        final Evidence stored = database.insert(certificate(), 0);
        final KnowledgeDatabase again = new KnowledgeDatabase(connection, "again");
        assertEquals(1, count("knowledge_schema"));
        final Evidence loaded = again.load().getEvidence().get(0);
        //images of another store are other images, with the same bytes
        assertEquals(stored.withImage(Image.NONE), loaded.withImage(Image.NONE));
        assertEquals(stored.getImage().read(), loaded.getImage().read());
    }

    @Test
    public void roundTrip() throws SQLException, IOException {
        final Evidence certificate = certificate();
        final Evidence first = database.insert(certificate, 0);
        assertNotEquals(certificate.getId(), first.getId());
        assertEquals(certificate.getName(), first.getName());
        assertTrue("read when needed", first.getImage().isStored());
        assertEquals(certificate.getImage().read(), first.getImage().read());
        assertEquals(certificate.getSnippet(), first.getSnippet());
        final Evidence unnamed = database.insert(new Evidence(new ImmutableFileBlob()), 1);
        assertNotEquals(first.getId(), unnamed.getId());

        final KnowledgeDatabase.Content content = database.load();
        assertEquals(Arrays.asList(first, unnamed), content.getEvidence());
        assertTrue(content.getWarnings().isEmpty());
        //object order is the stored one, not the id order
        assertEquals(3, content.getEvidence().get(0).getSnippet().getInstances().get(0).getId());
    }

    @Test
    public void tablesArePlainSql() throws SQLException {
        final Evidence stored = database.insert(certificate(), 0);
        try(final Statement statement = connection.createStatement();
            final ResultSet result = statement.executeQuery(
                    "SELECT e.name, i.id, i.type_name, v.attribute, v.text_value, v.date_value, v.reference"
                  + " FROM evidence e JOIN instance i ON i.evidence = e.id"
                  + " JOIN instance_value v ON v.evidence = i.evidence AND v.instance = i.id"
                  + " WHERE e.id = " + stored.getId()
                  + " ORDER BY i.ordinal, v.attribute")) {
            final StringBuilder rows = new StringBuilder();
            while(result.next()) {
                rows.append(result.getString(1)).append(" #").append(result.getInt(2)).append(' ')
                    .append(result.getString(3)).append('.').append(result.getString(4)).append('=')
                    .append(result.getString(5)).append('|').append(result.getDate(6)).append('|')
                    .append(result.getObject(7)).append('\n');
            }
            assertEquals("Geburtsurkunde.jpg #3 Person.birth=null|null|1\n"
                       + "Geburtsurkunde.jpg #3 Person.forename=Paul|null|null\n"
                       + "Geburtsurkunde.jpg #3 Person.surname=Huber|null|null\n"
                       + "Geburtsurkunde.jpg #1 Event.location=null|null|7\n"
                       + "Geburtsurkunde.jpg #1 Event.timestamp=null|2000-01-01|null\n"
                       + "Geburtsurkunde.jpg #7 Location.name=Graz|null|null\n", rows.toString());
        }
    }

    @Test
    public void updateWritesOnlyChanges() throws SQLException, IOException {
        final Evidence stored = database.insert(certificate(), 0);
        //the image column is never read for a rename
        final Evidence renamed = stored.withName("renamed.jpg");
        assertSame(renamed, database.update(stored, renamed, NONE));
        assertEquals(Collections.singletonList(renamed), database.load().getEvidence());

        final ImmutableBlob nine = new ImmutableBlob(new byte[]{9});
        final Evidence reimaged = database.update(renamed,
                renamed.withName("new.png").withImage(Image.of(nine)), NONE);
        assertTrue("read when needed", reimaged.getImage().isStored());
        assertEquals(nine, reimaged.getImage().read());
        final Evidence redescribed = reimaged.withSnippet(new Snippet(Collections.singletonList(
                new Instance(1, "Location", values("name", "Wien")))));
        database.update(reimaged, redescribed, NONE);
        assertEquals(Collections.singletonList(redescribed), database.load().getEvidence());
        assertEquals(1, count("instance"));
        assertEquals(1, count("instance_value"));
    }

    @Test
    public void failedUpdateChangesNothing() throws SQLException {
        final Evidence stored = database.insert(certificate(), 0);
        final Evidence dangling = stored.withSnippet(new Snippet(Collections.singletonList(
                new Instance(1, "Event", values("location", new Reference(99))))));
        try {
            database.update(stored, dangling, NONE);
            fail("a reference to a missing object");
        } catch(final SQLException ex) {
            assertTrue(ex.getSQLState(), ex.getSQLState().startsWith("23"));
        }
        assertEquals(Collections.singletonList(stored), database.load().getEvidence());
        assertTrue(connection.getAutoCommit());
    }

    @Test
    public void removeCascadesAndKeepsOrder() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        final Evidence c = database.insert(certificate(), 2);
        database.remove(Collections.singletonList(b), Arrays.asList(a, c));
        assertEquals(Arrays.asList(a, c), database.load().getEvidence());
        assertEquals(6, count("instance"));
        assertEquals(12, count("instance_value"));
    }

    @Test
    public void reorder() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(new Evidence(new ImmutableFileBlob("b", new byte[0])), 1);
        database.reorder(Arrays.asList(b, a));
        assertEquals(Arrays.asList(b, a), database.load().getEvidence());
    }

    @Test
    public void replaceSchemaDropsWhatDoesntFit() throws SQLException, SchemaException {
        final Evidence stored = database.insert(certificate(), 0);
        final Schema schema = Schema.parse("type Person { Text forename }");
        final Evidence migrated = stored.withSnippet(new Snippet(Collections.singletonList(
                new Instance(3, "Person", values("forename", "Paul")))));
        database.replaceSchema(schema, Collections.singletonList(stored),
                Collections.singletonList(migrated), NONE);
        final KnowledgeDatabase.Content content = database.load();
        assertEquals(schema, content.getSchema());
        assertEquals(Collections.singletonList(migrated), content.getEvidence());
        assertEquals(1, count("instance_value"));
    }

    @Test
    public void constraintsKeepValuesSound() throws SQLException {
        final Evidence stored = database.insert(certificate(), 0);
        final String value = "INSERT INTO instance_value"
                + " (evidence, instance, attribute, ordinal, text_value, date_value, reference) VALUES (";
        final List<String> invalid = Arrays.asList(
                //two values at once
                value + stored.getId() + ", 7, 'x', 0, 'a', DATE '2000-01-01', NULL)",
                //no value
                value + stored.getId() + ", 7, 'x', 0, NULL, NULL, NULL)",
                //reference into another evidence's objects
                value + stored.getId() + ", 7, 'x', 0, NULL, NULL, 2)",
                //second schema row
                "INSERT INTO knowledge_schema VALUES (1, '', 'type X { }')",
                //evidence value of no evidence, with two values, without value
                "INSERT INTO evidence_value VALUES (999, 'page', '1', NULL)",
                "INSERT INTO evidence_value VALUES (" + stored.getId() + ", 'page', '1', DATE '2000-01-01')",
                "INSERT INTO evidence_value VALUES (" + stored.getId() + ", 'page', NULL, NULL)");
        for(final String sql : invalid) {
            try {
                execute(sql);
                fail(sql);
            } catch(final SQLException ex) {
                assertTrue(sql + ": " + ex.getSQLState(), ex.getSQLState().startsWith("23"));
            }
        }
    }

    @Test
    public void objectsOfAnyTypeWithAnyAttributes() throws SQLException {
        final Evidence stored = database.insert(certificate(), 0);
        execute("INSERT INTO instance VALUES (" + stored.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO instance_value (evidence, instance, attribute, ordinal, text_value) VALUES ("
                + stored.getId() + ", 7, 'population', 1, '300000')");
        final KnowledgeDatabase.Content content = database.load();
        assertTrue(content.getWarnings().toString(), content.getWarnings().isEmpty());
        final Snippet snippet = content.getEvidence().get(0).getSnippet();
        assertEquals("Dragon", snippet.getInstance(8).getType());
        assertEquals("300000", snippet.getInstance(7).get("population"));
        assertEquals("Graz", snippet.getInstance(7).get("name"));
    }

    @Test
    public void attributesKeepTheirOrder() throws SQLException {
        final Map<String, Object> values = values("zodiac", "Leo", "forename", "Paul",
                "baptism", LocalDate.of(1850, 3, 2), "alias", "Pauli");
        final Evidence stored = database.insert(new Evidence(new ImmutableFileBlob("o", new byte[0]))
                .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person", values)))), 0);
        assertEquals(new ArrayList<>(values.keySet()), new ArrayList<>(database.load().getEvidence()
                .get(0).getSnippet().getInstance(1).getValues().keySet()));
        assertEquals(stored, database.load().getEvidence().get(0));
    }

    @Test
    public void invalidStoredSchemaIsAnError() throws SQLException {
        for(final String column : new String[]{"object_types", "evidence_types"}) {
            execute("UPDATE knowledge_schema SET " + column + " = 'type {'");
            try {
                database.load();
                fail("invalid " + column);
            } catch(final SQLException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().contains("schema"));
            }
            execute("UPDATE knowledge_schema SET evidence_types = '', object_types = ''");
        }
    }

    private static Decision decision(final Decision.Kind kind, final Evidence a, final int ia,
                                     final Evidence b, final int ib) {
        return new Decision(kind, new InstanceKey(a.getId(), ia), new InstanceKey(b.getId(), ib));
    }

    @Test
    public void decisionsRoundTrip() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        final Decision same = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision distinct = decision(Decision.Kind.DISTINCT, a, 7, b, 7);
        database.changeDecisions(NONE, Arrays.asList(same, distinct));
        assertEquals(Arrays.asList(same, distinct), database.load().getDecisions());

        //changing the kind of a pair: withdraw, then add
        final Decision same7 = decision(Decision.Kind.SAME, a, 7, b, 7);
        database.changeDecisions(Collections.singletonList(distinct), Collections.singletonList(same7));
        assertEquals(Arrays.asList(same, same7), database.load().getDecisions());
        assertEquals(2, count("decision"));
    }

    @Test
    public void decisionsNeedTheirObjects() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        final List<Decision> invalid = Arrays.asList(
                decision(Decision.Kind.SAME, a, 3, b, 99), //no such object
                decision(Decision.Kind.SAME, a, 3, b, 3)); //fine, but rolled back with the first
        try {
            database.changeDecisions(NONE, invalid);
            fail("unknown object");
        } catch(final SQLException ex) {
            assertTrue(ex.getSQLState(), ex.getSQLState().startsWith("23"));
        }
        assertEquals(0, count("decision"));
        for(final String sql : Arrays.asList(
                "INSERT INTO decision VALUES ('maybe', " + a.getId() + ", 3, " + b.getId() + ", 3)",
                "INSERT INTO decision VALUES ('same', " + a.getId() + ", 3, " + a.getId() + ", 3)")) {
            try {
                execute(sql);
                fail(sql);
            } catch(final SQLException ex) {
                assertTrue(sql + ": " + ex.getSQLState(), ex.getSQLState().startsWith("23"));
            }
        }
    }

    @Test
    public void decisionsGoWithTheirObjects() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        final Evidence c = database.insert(certificate(), 2);
        final Decision ab = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision bc = decision(Decision.Kind.DISTINCT, b, 1, c, 1);
        final Decision ac = decision(Decision.Kind.SAME, a, 7, c, 7);
        database.changeDecisions(NONE, Arrays.asList(ab, bc, ac));

        //editing b without telling about its decisions loses them...
        final Evidence b2 = b.withSnippet(b.getSnippet().renumbered());
        database.update(b, b2, NONE);
        assertEquals(Collections.singletonList(ac), database.load().getDecisions());
        //...the caller passes them, following the new ids (#3 -> #1, #1 -> #2)
        database.changeDecisions(NONE, Arrays.asList(
                decision(Decision.Kind.SAME, a, 3, b2, 1), decision(Decision.Kind.DISTINCT, b2, 2, c, 1)));
        final Evidence b3 = b2.withName("renamed");
        database.update(b2, b3, NONE); //objects unchanged: decisions untouched
        assertEquals(3, count("decision"));
        final Evidence b4 = b3.withSnippet(new Snippet(Arrays.asList( //the location removed
                b3.getSnippet().getInstances().get(0),
                new Instance(2, "Event", values("timestamp", LocalDate.of(2000, 1, 1))))));
        final List<Decision> after = Arrays.asList(ac, decision(Decision.Kind.SAME, a, 3, b4, 1),
                decision(Decision.Kind.DISTINCT, b4, 2, c, 1));
        database.update(b3, b4, after);
        assertEquals(new java.util.HashSet<>(after), new java.util.HashSet<>(database.load().getDecisions()));

        //removing evidence takes its decisions along
        database.remove(Collections.singletonList(c), Arrays.asList(a, b4));
        assertEquals(Collections.singletonList(decision(Decision.Kind.SAME, a, 3, b4, 1)),
                database.load().getDecisions());
    }

    @Test
    public void schemaChangeKeepsDecisionsOfKeptObjects() throws SQLException, SchemaException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        final Decision persons = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision locations = decision(Decision.Kind.DISTINCT, a, 7, b, 7);
        database.changeDecisions(NONE, Arrays.asList(persons, locations));
        final Schema schema = Schema.parse("type Person { Text forename }");
        final List<Evidence> old = Arrays.asList(a, b);
        final List<Evidence> migrated = Arrays.asList(
                a.withSnippet(new Snippet(Collections.singletonList(new Instance(3, "Person", values("forename", "Paul"))))),
                b.withSnippet(new Snippet(Collections.singletonList(new Instance(3, "Person", values("forename", "Paul"))))));
        database.replaceSchema(schema, old, migrated, Collections.singletonList(persons));
        assertEquals(Collections.singletonList(persons), database.load().getDecisions());
    }

    @Test
    public void decisionsAboutObjectsOfAnyType() throws SQLException {
        final Evidence a = database.insert(certificate(), 0);
        final Evidence b = database.insert(certificate(), 1);
        execute("INSERT INTO instance VALUES (" + a.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO instance VALUES (" + b.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO decision VALUES ('same', " + a.getId() + ", 8, " + b.getId() + ", 8)");
        final KnowledgeDatabase.Content content = database.load();
        assertEquals(Collections.singletonList(decision(Decision.Kind.SAME, a, 8, b, 8)),
                content.getDecisions());
        assertTrue(content.getWarnings().toString(), content.getWarnings().isEmpty());
    }

    @Test
    public void shutdownIsAddedForInProcessDatabases() {
        assertEquals("jdbc:hsqldb:file:x;shutdown=true", KnowledgeDatabase.withShutdown("jdbc:hsqldb:file:x"));
        assertEquals("jdbc:hsqldb:mem:x;shutdown=false", KnowledgeDatabase.withShutdown("jdbc:hsqldb:mem:x;shutdown=false"));
        assertEquals("jdbc:hsqldb:hsql://host/db", KnowledgeDatabase.withShutdown("jdbc:hsqldb:hsql://host/db"));
    }

    /** The certificate with the ink of Paul's forename and of the place. */
    static Evidence withInk() {
        final Bitmap word = new Bitmap(30, 8);
        word.set(2, 3, true);
        word.set(25, 6, true);
        final Bitmap place = new Bitmap(5, 5);
        place.set(4, 4, true);
        final List<Instance> instances = new ArrayList<>();
        for(final Instance instance : certificate().getSnippet().getInstances()) {
            final Map<String, Ink> ink = new LinkedHashMap<>();
            if(instance.getId() == 3) {
                ink.put("forename", Ink.of(word, 100, 40));
            } else if(instance.getId() == 7) {
                ink.put("name", Ink.of(place, 0, 0));
            }
            instances.add(new Instance(instance.getId(), instance.getType(), instance.getValues(), ink));
        }
        return certificate().withSnippet(new Snippet(instances));
    }

    @Test
    public void inkIsStoredWithItsValue() throws SQLException {
        final Evidence stored = database.insert(withInk(), 0);
        assertEquals(2, count("instance_ink"));
        final KnowledgeDatabase again = new KnowledgeDatabase(connection, "again");
        final Evidence loaded = again.load().getEvidence().get(0);
        assertEquals(stored.withImage(Image.NONE), loaded.withImage(Image.NONE));
        assertEquals(new java.awt.Rectangle(102, 43, 24, 4),
                loaded.getSnippet().getInstance(3).getInk().get("forename").getBounds());

        //ink without its value is left out, and goes with its objects
        final Map<String, Object> unnamed = new LinkedHashMap<>(stored.getSnippet().getInstance(3).getValues());
        unnamed.remove("forename");
        final List<Instance> instances = new ArrayList<>(stored.getSnippet().getInstances());
        instances.set(0, new Instance(3, "Person", unnamed, stored.getSnippet().getInstance(3).getInk()));
        final Evidence forgotten = database.update(stored, stored.withSnippet(new Snippet(instances)), NONE);
        assertEquals(1, count("instance_ink"));
        assertEquals(forgotten.withImage(Image.NONE), database.load().getEvidence().get(0).withImage(Image.NONE));
        database.remove(Collections.singletonList(forgotten), Collections.<Evidence>emptyList());
        assertEquals(0, count("instance_ink"));
    }

    @Test
    public void inkIsPlainSqlToo() throws SQLException {
        database.insert(withInk(), 0);
        try {
            execute("INSERT INTO instance_ink (evidence, instance, attribute, x, y, png)"
                  + " SELECT evidence, instance, 'surname', -1, 0, png FROM instance_ink WHERE attribute = 'name'");
            fail("ink is in the image");
        } catch(final SQLException expected) {
        }
        try {
            execute("INSERT INTO instance_ink (evidence, instance, attribute, x, y, png)"
                  + " SELECT evidence, instance, 'religion', 0, 0, png FROM instance_ink WHERE attribute = 'name'");
            fail("ink needs its value");
        } catch(final SQLException expected) {
        }
        execute("UPDATE instance_ink SET png = X'0102'");
        try {
            database.load();
            fail("broken ink");
        } catch(final SQLException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("ink of"));
        }
    }
}
