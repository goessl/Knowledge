package knowledge;

import betterswing.blobs.ImmutableFileBlob;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;
import knowledge.graph.Decision;
import knowledge.graph.Entity;
import knowledge.graph.KnowledgeGraph;
import knowledge.graph.Merger;
import knowledge.schema.Schema;
import org.junit.Test;
import static org.junit.Assert.*;



public class SearchTest {

    private static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put((String)pairs[i], pairs[i+1]);
        }
        return values;
    }

    /** Taufe Jörg Huber, 02.03.1850 in St. Andrä */
    private static Evidence baptism() {
        return new Evidence(new ImmutableFileBlob("Taufbuch 3.jpg", new byte[]{1})).withId("1")
                .withType("ChurchRecord", values("parish", "St. Andrä", "page", "12"))
                .withSnippet(new Snippet(Arrays.asList(
                        new Instance(1, "Person", values("forename", "Jörg", "surname", "Huber",
                                "birth", new Reference(2))),
                        new Instance(2, "Event", values("timestamp", LocalDate.of(1850, 3, 2))))));
    }

    private static boolean finds(final String text, final Evidence evidence) {
        return Search.of(text).matches(evidence);
    }



    @Test
    public void emptySearchMatchesEverything() {
        assertTrue(Search.of("  ").isEmpty());
        assertEquals(Search.NONE, Search.of(""));
        assertTrue(Search.NONE.matches(baptism()));
        assertTrue(Search.NONE.matches(new Evidence(new ImmutableFileBlob())));
    }

    @Test
    public void allWordsAnywhereIgnoringCaseAndAccents() {
        final Evidence baptism = baptism();
        assertTrue(finds("huber", baptism));
        assertTrue(finds("JORG", baptism));
        assertTrue("accents on both sides", finds("andrä", baptism));
        assertTrue(finds("andra", baptism));
        assertTrue("name", finds("taufbuch", baptism));
        assertTrue("evidence type", finds("churchrecord", baptism));
        assertTrue("object type and value", finds("Person Huber", baptism));
        assertTrue("dates as shown", finds("02.03.1850", baptism));
        assertTrue(finds("1850", baptism));
        assertFalse("all words", finds("Huber Maria", baptism));
        assertFalse(finds("Location", baptism));
        assertEquals(Search.of("Jörg  huber"), Search.of(" jorg HUBER "));
        assertEquals("jorg huber", Search.of("Jörg Huber").toString());
    }

    @Test
    public void entitiesByTypeAndValues() {
        final KnowledgeGraph graph = Merger.merge(Schema.EMPTY, Collections.singletonList(baptism()),
                Collections.<Decision>emptyList());
        int persons = 0, events = 0;
        for(final Entity entity : graph.getEntities()) {
            persons += Search.of("person huber").matches(entity) ? 1 : 0;
            events += Search.of("Event 1850").matches(entity) ? 1 : 0;
            assertFalse("references aren't text", Search.of("event").matches(entity)
                    && entity.getType().equals("Person"));
        }
        assertEquals(1, persons);
        assertEquals(1, events);
    }
}
