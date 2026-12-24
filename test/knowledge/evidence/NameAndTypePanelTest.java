package knowledge.evidence;

import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.InvalidInputException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JComboBox;
import knowledge.schema.Schema;
import knowledge.schema.SchemaException;
import org.junit.Test;
import static org.junit.Assert.*;



public class NameAndTypePanelTest {

    private static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put((String)pairs[i], pairs[i+1]);
        }
        return values;
    }

    private static Evidence evidence(final String name, final byte content) {
        return new Evidence(new ImmutableFileBlob(name, new byte[]{content})).withId("1");
    }



    @Test
    public void changesListEveryDifference() {
        final Evidence before = evidence("a.jpg", (byte)1).withType("ChurchRecord",
                values("parish", "St. Andrä", "page", "12"));
        assertEquals(Collections.<String>emptyList(), NameAndTypePanel.changes(before, before));

        final Evidence after = evidence("b.jpg", (byte)2).withType("ChurchRecord",
                values("parish", "St. Andrä", "page", "13", "date", LocalDate.of(1820, 1, 2)));
        assertEquals(Arrays.asList(
                "Name: a.jpg → b.jpg",
                "Image: replaced by another one",
                "page: \"12\" → \"13\"",
                "date: — → \"" + Describer.formatValue(LocalDate.of(1820, 1, 2)) + "\""),
                NameAndTypePanel.changes(before, after));
    }

    @Test
    public void changesOfTheType() {
        final Evidence without = evidence("a.jpg", (byte)1);
        final Evidence with = without.withType("MatriculaOnline", values("url", "u"));
        assertEquals(Arrays.asList("Type: — → MatriculaOnline", "url: — → \"u\""),
                NameAndTypePanel.changes(without, with));
        assertEquals(Arrays.asList("Type: MatriculaOnline → —", "url: \"u\" → —"),
                NameAndTypePanel.changes(with, without));
    }

    @Test
    public void editsNameTypeAndValues() throws InvalidInputException, SchemaException {
        final Schema schema = Schema.parse("type Letter { Text! sender, Date written }", "");
        final Evidence letter = evidence("l.jpg", (byte)1).withType("Letter",
                values("written", LocalDate.of(1890, 1, 2), "sender", "Maria", "unknown", "x"));
        final NameAndTypePanel panel = new NameAndTypePanel(schema);
        panel.set(letter);
        //the type's in its order, then the evidence's own
        assertEquals(letter.getValues(), panel.get().getValues());
        assertEquals(Arrays.asList("sender", "written", "unknown"),
                new ArrayList<>(panel.get().getValues().keySet()));
        assertFalse(panel.isDirty());
        assertEquals("l.jpg", panel.get().getName());
        assertSame("the objects stay", letter.getSnippet(), panel.get().getSnippet());

        final Evidence untyped = evidence("u.jpg", (byte)1);
        panel.set(untyped);
        assertFalse(panel.isDirty());
        assertEquals(untyped, panel.get());
    }

    @Test
    public void ownAttributesStayWhenTheTypeChanges() throws Exception {
        final Schema schema = Schema.parse("type Letter { Text sender, Text note }", "");
        final NameAndTypePanel panel = new NameAndTypePanel(schema);
        final Evidence untyped = evidence("n.jpg", (byte)1).withType(null,
                values("note", "torn", "seen", LocalDate.of(2020, 5, 1)));
        panel.set(untyped);
        assertFalse(panel.isDirty());
        assertEquals(untyped, panel.get());

        //the type's note is the own one's now, seen stays the evidence's own
        final JComboBox<?> cbType = (JComboBox<?>)field(panel, "cbType");
        cbType.setSelectedItem(schema.getEvidenceType("Letter"));
        assertEquals("Letter", panel.get().getType());
        assertEquals(untyped.getValues(), panel.get().getValues());
        assertTrue(panel.isDirty());

        final Method remove = NameAndTypePanel.class.getDeclaredMethod("onRemoveAttribute", String.class);
        remove.setAccessible(true);
        remove.invoke(panel, "seen");
        assertEquals(values("note", "torn"), panel.get().getValues());
        cbType.setSelectedIndex(0);
        assertNull(panel.get().getType());
        assertTrue("note went with the type", panel.get().getValues().isEmpty());
    }

    private static Object field(final Object object, final String name) throws ReflectiveOperationException {
        final Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    @Test
    public void requiredValuesMustBeEntered() throws SchemaException {
        final Schema schema = Schema.parse("type Letter { Text! sender }", "");
        final NameAndTypePanel panel = new NameAndTypePanel(schema);
        panel.set(evidence("l.jpg", (byte)1).withType("Letter", values("sender", " ")));
        try {
            panel.get();
            fail("sender is required");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("sender"));
        }
    }
}
