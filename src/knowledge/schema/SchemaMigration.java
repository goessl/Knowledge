package knowledge.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import knowledge.evidence.Evidence;



/**
 * Fits evidence to (changed) evidence types. Values are never dropped:
 * evidence types are templates like object types, they only require values.
 * Values of attributes the type hasn't got are the evidence's own, a value
 * that doesn't fit its attribute (e.g. text after it became a date) stays
 * as it is. Evidence of a type the schema hasn't got any more loses its
 * type, its values stay as its own. Missing required values can't be made
 * up: see {@link #incomplete}.
 * <p>
 * Objects are never touched.
 */
public final class SchemaMigration {
    private SchemaMigration() { }



    /**
     * @param schema target schema
     * @param evidence evidence to check
     * @return the evidence that would lose its type, empty if all fits
     */
    public static List<String> check(final Schema schema, final List<Evidence> evidence) {
        final List<String> problems = new ArrayList<>();
        for(final Evidence e : evidence) {
            conform(schema, e, problems);
        }
        return problems;
    }

    /**
     * @param schema target schema
     * @param evidence evidence to fit
     * @return fitted evidence, the elements that fit as they were
     */
    public static List<Evidence> apply(final Schema schema, final List<Evidence> evidence) {
        final List<Evidence> result = new ArrayList<>();
        for(final Evidence e : evidence) {
            result.add(conform(schema, e, null));
        }
        return result;
    }

    /**
     * @param schema schema the evidence fits
     * @param evidence evidence to check
     * @return the evidence missing required values, e.g. because they became
     *         required, with what is missing
     */
    public static List<String> incomplete(final Schema schema, final List<Evidence> evidence) {
        final List<String> result = new ArrayList<>();
        for(final Evidence e : evidence) {
            final List<Attribute> missing = missing(schema, e);
            if(!missing.isEmpty()) {
                final StringJoiner names = new StringJoiner(", ");
                missing.forEach(attribute -> names.add(attribute.getName()));
                result.add(e + ": " + e.getType() + " without " + names);
            }
        }
        return result;
    }

    /** @return the required attributes of the evidence's type without value */
    public static List<Attribute> missing(final Schema schema, final Evidence evidence) {
        final Type type = schema.getEvidenceType(evidence.getType());
        return type!=null ? type.getMissing(evidence.getValues()) : Collections.<Attribute>emptyList();
    }

    /**
     * @param schema target schema
     * @param evidence evidence to fit
     * @param problems where to report evidence losing its type, nullable
     * @return the evidence fitted: without type if its type is unknown, the
     *         values of its type's attributes first, in their order; the
     *         evidence itself if it fits
     */
    public static Evidence conform(final Schema schema, final Evidence evidence,
                                   final List<String> problems) {
        if(evidence.getType() == null) {
            return evidence;
        }
        final Type type = schema.getEvidenceType(evidence.getType());
        if(type == null) {
            report(problems, evidence + ": the type " + evidence.getType() + " is gone, its values stay");
            return evidence.withType(null, evidence.getValues());
        }
        final Map<String, Object> values = new LinkedHashMap<>();
        for(final Attribute attribute : type.getAttributes()) {
            final Object value = evidence.getValues().get(attribute.getName());
            if(value != null) {
                values.put(attribute.getName(), value);
            }
        }
        values.putAll(evidence.getValues()); //its own after them
        return new ArrayList<>(values.keySet()).equals(new ArrayList<>(evidence.getValues().keySet()))
               ? evidence : evidence.withType(type.getName(), values);
    }

    private static void report(final List<String> problems, final String problem) {
        if(problems != null) {
            problems.add(problem);
        }
    }
}
