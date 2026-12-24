package knowledge.graph;

import betterswing.blobs.ImmutableFileBlob;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import knowledge.evidence.Describer;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.schema.Schema;
import knowledge.schema.SchemaException;
import org.junit.Test;
import static org.junit.Assert.*;



public class MergerTest {

    private static final Schema SCHEMA;
    static {
        try {
            SCHEMA = Schema.parse(
                    "type Location { Text name }\n"
                    + "type Event { Date timestamp, Location location }\n"
                    + "type Person { Text forename, Text surname,"
                    + " Event birth, Event death, Person father }\n"
                    + "type Marriage { Person husband, Person wife }");
        } catch(final SchemaException ex) {
            throw new IllegalStateException(ex);
        }
    }



    private static Instance object(final int id, final String type,
                                   final Object... attributesAndValues) {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(int i=0; i<attributesAndValues.length; i+=2) {
            values.put((String)attributesAndValues[i], attributesAndValues[i+1]);
        }
        return new Instance(id, type, values);
    }

    private static Reference ref(final int id) {
        return new Reference(id);
    }

    private static Evidence evidence(final String name, final Instance... instances) {
        return new Evidence(new ImmutableFileBlob(name + ".jpg", new byte[0])).withId(name)
                .withSnippet(new Snippet(Arrays.asList(instances)));
    }

    private static KnowledgeGraph merge(final Collection<Decision> decisions,
                                        final Evidence... evidence) {
        return Merger.merge(SCHEMA, Arrays.asList(evidence), decisions);
    }

    private static KnowledgeGraph merge(final Evidence... evidence) {
        return merge(Collections.<Decision>emptyList(), evidence);
    }

    private static List<Entity> of(final KnowledgeGraph graph, final String type) {
        final List<Entity> result = new ArrayList<>();
        for(final Entity entity : graph.getEntities()) {
            if(entity.getType().equals(type)) {
                result.add(entity);
            }
        }
        return result;
    }

    private static Entity entity(final KnowledgeGraph graph, final String evidenceId, final int id) {
        return graph.getEntity(new InstanceKey(evidenceId, id));
    }

    private static LocalDate date(final int year, final int month, final int day) {
        return LocalDate.of(year, month, day);
    }



    @Test
    public void sameLocationsAreMerged() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Location", "name", "Graz")),
                evidence("b", object(1, "Location", "name", " graz ")),
                evidence("c", object(1, "Location", "name", "Wien")));
        assertEquals(2, graph.getEntities().size());
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertEquals(2, entity(graph, "a", 1).getMembers().size());
        assertEquals(2, entity(graph, "a", 1).getValues(0).get(0).getEvidence().size());
    }

    @Test
    public void eventsSharingAMergedLocation() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Event", "timestamp", date(2000, 1, 1), "location", ref(2)),
                              object(2, "Location", "name", "Graz")),
                evidence("b", object(1, "Event", "timestamp", date(1950, 5, 5), "location", ref(2)),
                              object(2, "Location", "name", "Graz")));
        assertEquals(1, of(graph, "Location").size());
        assertEquals(2, of(graph, "Event").size());
        final Entity location = of(graph, "Location").get(0);
        for(final Entity event : of(graph, "Event")) {
            assertSame(location, event.getReference(1));
        }
    }

    @Test
    public void partialPersonIsMergedIntoTheComplete() {
        final KnowledgeGraph graph = merge(
                evidence("certificate",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1), "location", ref(3)),
                        object(3, "Location", "name", "Graz")),
                evidence("mention", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(2, persons.get(0).getMembers().size());
        assertNotNull(persons.get(0).getReference(2));
        assertEquals(date(2000, 1, 1), persons.get(0).getReference(2).getValues(0).get(0).getValue());
    }

    @Test
    public void transitiveCompletion() {
        final KnowledgeGraph graph = merge(
                evidence("birth",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1900, 1, 1))),
                evidence("death",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "death", ref(2)),
                        object(2, "Event", "timestamp", date(1980, 1, 1))),
                evidence("mention", object(1, "Person", "surname", "Huber", "forename", "paul")));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(3, persons.get(0).getMembers().size());
        assertNotNull(persons.get(0).getReference(2));
        assertNotNull(persons.get(0).getReference(3));
        assertFalse(persons.get(0).hasConflict());
    }

    @Test
    public void conflictingNamesAreNotMerged() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Maria", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void emptyStringIsAValueButNoAgreement() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "")),
                evidence("b", object(1, "Person", "forename", "")),
                evidence("c", object(1, "Person", "forename", "", "surname", "Huber")),
                evidence("d", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(4, of(graph, "Person").size());
    }

    @Test
    public void ambiguousPartialPersonStaysApart() {
        final KnowledgeGraph graph = merge(
                evidence("paul", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("maria", object(1, "Person", "forename", "Maria", "surname", "Huber")),
                evidence("huber", object(1, "Person", "surname", "Huber")));
        assertEquals(3, of(graph, "Person").size());
    }

    @Test
    public void unambiguousPartialPersonWithDuplicates() {
        final KnowledgeGraph graph = merge(
                evidence("paul1", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("paul2", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("huber", object(1, "Person", "surname", "Huber")));
        assertEquals(1, of(graph, "Person").size());
    }

    @Test
    public void instancesOfOneEvidenceAreNeverMerged() {
        final KnowledgeGraph graph = merge(
                evidence("baptism",
                        object(1, "Person", "forename", "Johann", "surname", "Huber"),
                        object(2, "Person", "forename", "Johann", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void fatherAndSonOfTheSameName() {
        final KnowledgeGraph graph = merge(
                evidence("son",
                        object(1, "Person", "forename", "Johann", "surname", "Huber",
                                "birth", ref(3), "father", ref(2)),
                        object(2, "Person", "forename", "Johann", "surname", "Huber"),
                        object(3, "Event", "timestamp", date(1850, 3, 1))),
                evidence("father",
                        object(1, "Person", "forename", "Johann", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1820, 5, 5))));
        assertEquals(2, of(graph, "Person").size());
        final Entity son = entity(graph, "son", 1);
        final Entity father = entity(graph, "son", 2);
        assertSame(father, entity(graph, "father", 1));
        assertSame(father, son.getReference(4));
        assertEquals(date(1820, 5, 5), father.getReference(2).getValues(0).get(0).getValue());
    }

    @Test
    public void mergingPersonsMergesTheirBirths() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "location", ref(3)),
                        object(3, "Location", "name", "Graz")));
        assertEquals(1, of(graph, "Person").size());
        final List<Entity> events = of(graph, "Event");
        assertEquals(1, events.size());
        assertEquals(date(2000, 1, 1), events.get(0).getValues(0).get(0).getValue());
        assertNotNull(events.get(0).getReference(1));
    }

    @Test
    public void conflictingBirthsKeepPersonsApart() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1950, 5, 5))));
        assertEquals(2, of(graph, "Person").size());
        assertEquals(2, of(graph, "Event").size());
    }

    @Test
    public void classesWithoutPrimitivesMergeOnlyByPropagation() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Marriage", "husband", ref(2)),
                        object(2, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b",
                        object(1, "Marriage", "husband", ref(2)),
                        object(2, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(1, of(graph, "Person").size());
        assertEquals(2, of(graph, "Marriage").size());
        assertSame(of(graph, "Person").get(0), of(graph, "Marriage").get(0).getReference(0));
    }

    @Test
    public void distinctDecisionKeepsApart() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.DISTINCT,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void distinctBirthsKeepPersonsApart() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.DISTINCT,
                        new InstanceKey("a", 2), new InstanceKey("b", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Paul", "birth", ref(2)),
                        object(2, "Event")),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "birth", ref(2)),
                        object(2, "Event")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void sameDecisionKeepsConflictsAndPropagates() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.SAME,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a",
                        object(1, "Person", "forename", "Hans", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1850, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Johann", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1851, 1, 1))));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertTrue(persons.get(0).hasConflict(0));
        assertEquals("Hans|Johann Huber", persons.get(0).getLabel());
        assertEquals(1, of(graph, "Event").size());
        assertTrue(of(graph, "Event").get(0).hasConflict(0));
    }

    @Test
    public void sameDecisionRespectsDistinctParts() {
        final KnowledgeGraph graph = merge(
                Arrays.asList(
                        new Decision(Decision.Kind.SAME, new InstanceKey("a", 1), new InstanceKey("b", 1)),
                        new Decision(Decision.Kind.DISTINCT, new InstanceKey("a", 2), new InstanceKey("b", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Hans", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1850, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Johann", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1851, 1, 1))));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(2, of(graph, "Event").size());
        assertEquals(2, persons.get(0).getReferences(2).size());
        assertTrue(persons.get(0).hasConflict(2));
    }

    @Test
    public void conflictedGroupStillAbsorbsAgreeingEvidence() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.SAME,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Johann", "surname", "Huber")),
                evidence("c", object(1, "Person", "forename", "Johann", "surname", "Huber")),
                evidence("d", object(1, "Person", "forename", "Josef", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
        assertEquals(3, entity(graph, "a", 1).getMembers().size());
    }

    @Test
    public void danglingAndCrossClassDecisionsAreIgnored() {
        final KnowledgeGraph graph = merge(
                Arrays.asList(
                        new Decision(Decision.Kind.SAME, new InstanceKey("x", 1), new InstanceKey("a", 1)),
                        new Decision(Decision.Kind.SAME, new InstanceKey("a", 1), new InstanceKey("a", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Paul"),
                        object(2, "Location", "name", "Paul"),
                        object(3, "Ghost", "name", "Paul")));
        assertEquals(3, graph.getEntities().size());
        assertEquals(3, graph.getInstanceCount());
    }

    @Test
    public void classesWithoutTemplateMerge() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Occupation", "title", "Weber")),
                evidence("b", object(1, "Occupation", "title", "weber ", "guild", "Graz")),
                evidence("c", object(1, "Occupation", "title", "Bäcker")));
        final List<Entity> occupations = of(graph, "Occupation");
        assertEquals(2, occupations.size());
        final Entity weaver = entity(graph, "a", 1);
        assertSame(weaver, entity(graph, "b", 1));
        assertEquals(Arrays.asList("title", "guild"), weaver.getAttributes());
        assertEquals("Weber Graz", weaver.getLabel());
        assertEquals(Collections.singletonList("title"), entity(graph, "c", 1).getAttributes());
    }

    @Test
    public void attributesBesidesTheTemplateCount() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber", "religion", "rk")),
                evidence("b", object(1, "Person", "forename", "Paul", "surname", "Huber", "religion", "ev")),
                evidence("c", object(1, "Person", "surname", "Huber", "religion", "rk")));
        assertEquals("different religions keep them apart", 2, of(graph, "Person").size());
        final Entity paul = entity(graph, "a", 1);
        assertSame(paul, entity(graph, "c", 1));
        assertEquals("template first, then the others",
                Arrays.asList("forename", "surname", "birth", "death", "father", "religion"),
                paul.getAttributes());
        assertEquals("rk", paul.getValues("religion").get(0).getValue());
        assertTrue(paul.getValues("occupation").isEmpty());
    }

    @Test
    public void referencesBesidesTheTemplatePropagate() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "godfather", ref(2)),
                        object(2, "Person", "forename", "Josef", "surname", "Gruber")),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "godfather", ref(2)),
                        object(2, "Person", "surname", "Gruber", "occupation", ref(3)),
                        object(3, "Occupation", "title", "Weber")));
        assertEquals(2, of(graph, "Person").size());
        final Entity godfather = entity(graph, "a", 1).getReference("godfather");
        assertSame(entity(graph, "a", 2), godfather);
        assertSame(entity(graph, "b", 2), godfather);
        assertSame(of(graph, "Occupation").get(0), godfather.getReference("occupation"));
    }

    @Test
    public void typesMayDifferFromTheTemplate() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Event", "timestamp", "um 1850")),
                evidence("b", object(1, "Event", "timestamp", "Um 1850")),
                evidence("c", object(1, "Event", "timestamp", date(1850, 1, 1))));
        assertEquals(2, of(graph, "Event").size());
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
    }

    @Test
    public void labelOfObjectsBesidesTheTemplates() {
        final Evidence baptism = evidence("baptism",
                object(1, "Person", "religion", "rk", "forename", "Paul", "occupation", ref(2)),
                object(2, "Occupation", "title", "Weber"));
        assertEquals("#1 Person: Paul rk",
                Describer.summary(SCHEMA, baptism.getSnippet().getInstance(1)));
        assertEquals("#2 Occupation: Weber",
                Describer.summary(SCHEMA, baptism.getSnippet().getInstance(2)));
    }

    /** One of each isn't enough: the group of both fits neither of the others unambiguously. */
    @Test
    public void allObjectsOfMergedEntitiesStayTogether() {
        final Evidence[] evidence = {
            evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("b", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("c", object(1, "Person", "forename", "Johann", "surname", "Huber")),
            evidence("d", object(1, "Person", "forename", "Johann", "surname", "Huber"))};
        final KnowledgeGraph before = merge(evidence);
        assertEquals(2, before.getEntities().size());
        final List<InstanceKey> keys = new ArrayList<>();
        for(final Entity entity : before.getEntities()) {
            for(final Member member : entity.getMembers()) {
                keys.add(member.getKey());
            }
        }
        final KnowledgeGraph merged = merge(GraphPanel.same(keys), evidence);
        assertEquals(1, merged.getEntities().size());
        assertEquals(4, merged.getEntities().get(0).getMembers().size());
    }

    @Test
    public void separatingOneKeepsTheOthersTogether() {
        final Evidence[] evidence = {
            evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("b", object(1, "Person", "forename", "Johann", "surname", "Huber")),
            evidence("c", object(1, "Person", "forename", "Josef", "surname", "Huber"))};
        final InstanceKey a = new InstanceKey("a", 1);
        final List<Decision> same = GraphPanel.same(Arrays.asList(a, new InstanceKey("b", 1), new InstanceKey("c", 1)));
        final Entity all = entity(merge(same, evidence), "a", 1);
        assertEquals(3, all.getMembers().size());

        final List<Decision> decisions = new ArrayList<>(GraphPanel.separate(all, Collections.singleton(a), same));
        for(final Decision old : same) { //as the project replaces them
            if(decisions.stream().noneMatch(old::isAboutSamePair)) {
                decisions.add(old);
            }
        }
        final KnowledgeGraph graph = merge(decisions, evidence);
        assertNotSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertSame(entity(graph, "b", 1), entity(graph, "c", 1));

        //merged automatically: nothing more than what was chosen
        final Entity automatic = entity(merge(evidence[0],
                evidence("e", object(1, "Person", "forename", "Hans", "surname", "Huber"))), "a", 1);
        assertEquals(1, GraphPanel.separate(automatic, Collections.singleton(a),
                Collections.<Decision>emptyList()).size());
    }

    @Test
    public void sameDecisionKeepsReferencesOfDifferentTypes() {
        final Evidence a = evidence("a", object(1, "Person", "forename", "Hans", "home", ref(2)),
                object(2, "Location", "name", "Graz"));
        final Evidence b = evidence("b", object(1, "Person", "forename", "Johann", "home", ref(2)),
                object(2, "Residence", "name", "Graz"));
        final KnowledgeGraph graph = merge(
                GraphPanel.same(Arrays.asList(new InstanceKey("a", 1), new InstanceKey("b", 1))), a, b);
        final Entity person = entity(graph, "a", 1);
        assertSame(person, entity(graph, "b", 1));
        final int home = person.indexOf("home");
        assertTrue(person.hasConflict(home));
        assertEquals(2, person.getReferences(home).size());
        assertEquals(Arrays.asList(a), person.getReferenceEvidence(home, entity(graph, "a", 2)));
        assertEquals(Arrays.asList(b), person.getReferenceEvidence(home, entity(graph, "b", 2)));
    }
}
