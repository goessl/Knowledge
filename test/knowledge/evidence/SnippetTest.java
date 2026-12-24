package knowledge.evidence;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import knowledge.ink.Bitmap;
import knowledge.ink.Ink;
import knowledge.schema.Renaming;
import org.junit.Test;
import static org.junit.Assert.*;



public class SnippetTest {

    @Test
    public void renumberedFollowsOrderAndReferences() {
        final Map<String, Object> person = new LinkedHashMap<>();
        person.put("forename", "Paul");
        person.put("birth", new Reference(2));
        person.put("death", new Reference(42)); //dangling
        final Snippet snippet = new Snippet(Arrays.asList(
                new Instance(7, "Person", person),
                new Instance(2, "Event", Collections.singletonMap("location", new Reference(9))),
                new Instance(9, "Location")));

        final Map<Integer, Integer> expected = new LinkedHashMap<>();
        expected.put(7, 1);
        expected.put(2, 2);
        expected.put(9, 3);
        assertEquals(expected, snippet.renumbering());

        final Map<String, Object> renumberedPerson = new LinkedHashMap<>();
        renumberedPerson.put("forename", "Paul");
        renumberedPerson.put("birth", new Reference(2));
        assertEquals(new Snippet(Arrays.asList(
                new Instance(1, "Person", renumberedPerson),
                new Instance(2, "Event", Collections.singletonMap("location", new Reference(3))),
                new Instance(3, "Location"))), snippet.renumbered());
    }

    @Test
    public void renumberingSwapsWithoutCollisions() {
        final Snippet snippet = new Snippet(Arrays.asList(
                new Instance(2, "Person", Collections.singletonMap("father", new Reference(1))),
                new Instance(1, "Person")));
        assertEquals(new Snippet(Arrays.asList(
                new Instance(1, "Person", Collections.singletonMap("father", new Reference(2))),
                new Instance(2, "Person"))), snippet.renumbered());
    }

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(4, 4);
        bitmap.set(1, 1, true);
        return Ink.of(bitmap, x, 0);
    }

    @Test
    public void inkGoesWithItsValue() {
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("forename", "Paul");
        values.put("surname", null);
        final Map<String, Ink> ink = new LinkedHashMap<>();
        ink.put("forename", ink(10));
        ink.put("surname", ink(20)); //no value: left out
        ink.put("occupation", null);
        final Instance paul = new Instance(5, "Person", values, ink);
        assertEquals(Collections.singletonMap("forename", ink(10)), paul.getInk());
        assertNotEquals(new Instance(5, "Person", values), paul);
        assertEquals(new Instance(5, "Person", values, Collections.singletonMap("forename", ink(10))), paul);

        final Snippet renumbered = new Snippet(Collections.singletonList(paul)).renumbered();
        assertEquals(paul.getInk(), renumbered.getInstance(1).getInk());

        final Instance renamed = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", Collections.singletonMap("forename", "given")))
                .apply(paul);
        assertEquals(Collections.singletonMap("given", ink(10)), renamed.getInk());
    }
}
