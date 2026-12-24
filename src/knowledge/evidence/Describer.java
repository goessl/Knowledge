package knowledge.evidence;

import betterswing.localdate.LocalDateFormatter;
import java.time.LocalDate;
import java.util.StringJoiner;
import knowledge.schema.Schema;



/**
 * Human readable texts for values, evidence and objects.
 */
public final class Describer {
    private Describer() { }



    /** @return the text to put into HTML, e.g. of a tooltip */
    public static String escape(final String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /**
     * @param value nullable value
     * @return dates as dd.MM.yyyy (like the date fields), texts as they are
     */
    public static String formatValue(final Object value) {
        if(value == null) {
            return "<null>";
        } else if(value instanceof LocalDate) {
            return LocalDateFormatter.FORMATTER.format((LocalDate)value);
        } else {
            return value.toString();
        }
    }

    /**
     * @return the values of the evidence's attributes, e.g. "Diözesanarchiv ·
     *         St. Andrä · 12", empty without values
     */
    public static String values(final Evidence evidence) {
        final StringJoiner joiner = new StringJoiner(" · ");
        evidence.getValues().values().forEach(value -> joiner.add(formatValue(value)));
        return joiner.toString();
    }

    /**
     * @param schema its object types give the order
     * @return the text and date values, those of its type first, e.g. "Paul
     *         Huber", maybe empty
     */
    public static String label(final Schema schema, final Instance instance) {
        final StringJoiner joiner = new StringJoiner(" ");
        for(final String attribute : schema.inTypeOrder(instance.getType(), instance.getValues().keySet())) {
            final Object value = instance.get(attribute);
            if(!(value instanceof Reference)) {
                joiner.add(formatValue(value));
            }
        }
        return joiner.toString();
    }

    /**
     * @param schema its object types give the order
     * @return e.g. "#1 Person: Paul Huber" or "#1 Person"
     */
    public static String summary(final Schema schema, final Instance instance) {
        final String label = label(schema, instance);
        return "#" + instance.getId() + " " + instance.getType() + (label.isEmpty() ? "" : ": " + label);
    }
}
