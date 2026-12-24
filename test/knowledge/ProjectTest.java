package knowledge;

import betterswing.blobs.ImmutableFileBlob;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import knowledge.db.KnowledgeDatabase;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.graph.Decision;
import knowledge.graph.InstanceKey;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;



public class ProjectTest {

    private static final AtomicInteger DATABASES = new AtomicInteger();

    private Project project;



    private static Evidence evidence(final String name, final Instance... instances) {
        return new Evidence(new ImmutableFileBlob(name, new byte[]{1}))
                .withSnippet(new Snippet(Arrays.asList(instances)));
    }

    private static Instance person(final int id, final String forename) {
        return new Instance(id, "Person", Collections.singletonMap("forename", forename));
    }

    private KnowledgeDatabase connect() throws SQLException {
        return new KnowledgeDatabase(DriverManager.getConnection(
                "jdbc:hsqldb:mem:project" + DATABASES.incrementAndGet() + ";shutdown=true", "SA", ""),
                "test");
    }

    private static List<String> names(final Iterable<Evidence> evidence) {
        final List<String> names = new ArrayList<>();
        for(final Evidence e : evidence) {
            names.add(e.getName());
        }
        return names;
    }

    private List<String> names() {
        return names(project.getEvidence());
    }

    /** @return what the database has stored */
    private KnowledgeDatabase.Content stored() throws SQLException {
        return project.getDatabase().load();
    }

    @Before
    public void setUp() throws SQLException {
        project = new Project();
        project.open(connect());
    }

    @After
    public void tearDown() throws SQLException {
        project.close();
    }



    @Test
    public void listChangesAreStored() throws SQLException {
        for(final String name : Arrays.asList("a", "b", "c", "d")) {
            project.addEvidence(evidence(name));
        }
        final int[] indices = {2, 3};
        project.moveEvidence(indices, true);
        assertArrayEquals(new int[]{1, 2}, indices);
        project.removeEvidence(new int[]{0});
        assertEquals(Arrays.asList("c", "d", "b"), names());
        assertEquals(Arrays.asList("c", "d", "b"), names(stored().getEvidence()));
    }

    @Test
    public void renumberingKeepsDecisionsOnTheirObjects() throws SQLException {
        final Evidence a = project.addEvidence(evidence("a", person(5, "Paul"), person(2, "Maria")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul"), person(2, "Maria")));
        project.setDecisions(Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 5), new InstanceKey(b.getId(), 1)),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2))));

        final Evidence renumbered = a.withSnippet(a.getSnippet().renumbered());
        project.setEvidence(0, renumbered, a.getSnippet().renumbering());
        final List<Decision> expected = Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1)),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2)));
        assertEquals(expected, project.getDecisions());
        assertEquals(renumbered, stored().getEvidence().get(0));
        assertEquals(expected, stored().getDecisions()); //stored like that
    }

    @Test
    public void swappingEqualObjectsKeepsDecisions() throws SQLException {
        final Evidence a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Paul")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul")));
        final List<Decision> same = Collections.singletonList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1)));
        project.setDecisions(same);
        final Map<Integer, Integer> swapped = new HashMap<>();
        swapped.put(1, 2);
        swapped.put(2, 1);
        project.setEvidence(0, a.withName("renamed"), swapped);
        assertEquals(same, project.getDecisions());
        assertEquals("shown as stored", same, stored().getDecisions());
    }

    @Test
    public void decisionsAreStored() throws SQLException {
        final Evidence a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Maria")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul"), person(2, "Maria")));
        final Decision distinct = new Decision(Decision.Kind.DISTINCT,
                new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1));
        final Decision same = new Decision(Decision.Kind.SAME,
                new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2));
        project.decide(Arrays.asList(distinct, same));
        //merging overrules the distinct decision about the same pair
        final Decision merged = new Decision(Decision.Kind.SAME, distinct.getFirst(), distinct.getSecond());
        project.decide(Collections.singletonList(distinct), Collections.singletonList(merged));
        assertEquals(Arrays.asList(same, merged), project.getDecisions());
        assertEquals(new java.util.HashSet<>(Arrays.asList(same, merged)),
                new java.util.HashSet<>(stored().getDecisions()));

        project.removeEvidence(new int[]{1});
        assertTrue(project.getDecisions().isEmpty());
        assertTrue(stored().getDecisions().isEmpty());
    }

    @Test
    public void failedDecisionChangesNothing() throws SQLException {
        final Evidence a = project.addEvidence(evidence("a", person(1, "Paul")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul")));
        try {
            project.decide(Collections.singletonList(new Decision(Decision.Kind.SAME,
                    new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 9))));
            fail("no such object");
        } catch(final SQLException ex) {
            //expected
        }
        assertTrue(project.getDecisions().isEmpty());
    }

    @Test
    public void removedObjectsDropTheirDecisions() throws SQLException {
        final Evidence a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Maria")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul")));
        project.setDecisions(Collections.singletonList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 1))));
        //#2 removed, then #1 renumbered to... #1: the decision must not move to another object
        final Map<Integer, Integer> mapping = new HashMap<>();
        mapping.put(1, 1);
        project.setEvidence(0, a.withSnippet(new Snippet(Arrays.asList(person(1, "Paul"), person(2, "Anna")))), mapping);
        assertTrue(project.getDecisions().isEmpty());
    }

    @Test
    public void failedWritesChangeNothing() throws SQLException {
        project.addEvidence(evidence("a"));
        project.getDatabase().close(); //e.g. the server is gone
        try {
            project.addEvidence(evidence("b"));
            fail("closed connection");
        } catch(final SQLException ex) {
            //expected
        }
        try {
            project.removeEvidence(new int[]{0});
            fail("closed connection");
        } catch(final SQLException ex) {
            //expected
        }
        assertEquals(Collections.singletonList("a"), names());
    }

    @Test
    public void openingAnotherDatabaseClosesThePrevious() throws SQLException {
        final KnowledgeDatabase first = project.getDatabase();
        project.addEvidence(evidence("a"));
        project.open(connect());
        assertTrue(project.getEvidence().isEmpty());
        try {
            first.load();
            fail("closed");
        } catch(final SQLException ex) {
            //expected
        }
    }

    @Test
    public void schemaChangesFitEvidenceButKeepObjects() throws Exception {
        final Snippet objects = new Snippet(Arrays.asList(new Instance(1, "Person",
                Collections.singletonMap("birth", new Reference(2))), new Instance(2, "Event")));
        project.addEvidence(evidence("a").withSnippet(objects).withType(
                "ChurchRecord", Collections.singletonMap("parish", "St. Andrä")));
        project.setSchema(knowledge.schema.Schema.parse("", "type Person { Text forename }"));
        assertNull(project.getEvidence().get(0).getType());
        final Evidence stored = stored().getEvidence().get(0);
        assertEquals(objects, stored.getSnippet());
        assertNull(stored.getType());
        assertEquals("the values stay", Collections.singletonMap("parish", "St. Andrä"), stored.getValues());
        assertTrue("stored as fitted", stored().getWarnings().isEmpty());
    }

    @Test
    public void renamingEverywhereKeepsDecisions() throws Exception {
        final Evidence a = project.addEvidence(evidence("a", person(1, "Paul"), new Instance(2, "Job")));
        final Evidence b = project.addEvidence(evidence("b", person(1, "Paul")));
        final Decision same = new Decision(Decision.Kind.SAME,
                new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1));
        project.setDecisions(Collections.singletonList(same));
        project.setSchema(knowledge.schema.Schema.parse("", "type Person { Text forename }"));

        final knowledge.schema.SchemaChange change = new knowledge.schema.SchemaChange(
                knowledge.schema.Schema.parse("", "type Person { Text givenName }"),
                knowledge.schema.Renaming.NONE,
                new knowledge.schema.Renaming(Collections.<String, String>emptyMap(),
                        Collections.singletonMap("Person", Collections.singletonMap("forename", "givenName"))));
        final List<Evidence> renamed = change.rename(new ArrayList<>(project.getEvidence()));
        project.rewrite(change.getSchema(), renamed);
        assertEquals(renamed, new ArrayList<>(project.getEvidence()));
        final KnowledgeDatabase.Content stored = stored();
        assertEquals("type Person { Text givenName }", stored.getSchema().getObjectTypesText());
        assertEquals("Paul", stored.getEvidence().get(1).getSnippet().getInstance(1).get("givenName"));
        assertNull(stored.getEvidence().get(1).getSnippet().getInstance(1).get("forename"));
        assertEquals("Job", stored.getEvidence().get(0).getSnippet().getInstance(2).getType());
        assertEquals(Collections.singletonList(same), stored.getDecisions());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rewritingNeedsTheSameEvidence() throws Exception {
        project.addEvidence(evidence("a"));
        project.rewrite(project.getSchema(), Collections.<Evidence>emptyList());
    }
}
