package knowledge.schema;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.evidence.Snippet;



/**
 * Which types and attributes objects or evidence have, how often and with
 * which value types: the types in the order they first appear. Counted by
 * the names they have, whatever the schema says.
 */
public final class Usage {

    /** type to number of objects or evidence having it */
    private final Map<String, Integer> types = new LinkedHashMap<>();
    /** type to attribute to number of objects or evidence having it */
    private final Map<String, Map<String, Integer>> attributes = new LinkedHashMap<>();
    /** type to attribute to value type to number of values */
    private final Map<String, Map<String, Map<String, Integer>>> valueTypes = new LinkedHashMap<>();

    private Usage() { }



    /** @return what the objects of the evidence have */
    public static Usage ofObjects(final Collection<Evidence> evidence) {
        final Usage usage = new Usage();
        for(final Evidence e : evidence) {
            for(final Instance instance : e.getSnippet().getInstances()) {
                usage.add(instance.getType(), instance.getValues(), e.getSnippet());
            }
        }
        return usage;
    }

    /** @return what the evidence itself has: evidence types and their values */
    public static Usage ofEvidence(final Collection<Evidence> evidence) {
        final Usage usage = new Usage();
        for(final Evidence e : evidence) {
            if(e.getType() != null) {
                usage.add(e.getType(), e.getValues(), Snippet.EMPTY);
            }
        }
        return usage;
    }

    /** @param snippet where references point to */
    private void add(final String type, final Map<String, Object> values, final Snippet snippet) {
        types.merge(type, 1, Integer::sum);
        final Map<String, Integer> counts = attributes.computeIfAbsent(type, t -> new LinkedHashMap<>());
        final Map<String, Map<String, Integer>> valueTypeCounts =
                valueTypes.computeIfAbsent(type, t -> new LinkedHashMap<>());
        for(final Map.Entry<String, Object> value : values.entrySet()) {
            counts.merge(value.getKey(), 1, Integer::sum);
            final Map<String, Integer> byValueType =
                    valueTypeCounts.computeIfAbsent(value.getKey(), a -> new LinkedHashMap<>());
            final String valueType = valueTypeOf(snippet, value.getValue());
            if(valueType != null) {
                byValueType.merge(valueType, 1, Integer::sum);
            }
        }
    }

    /** @return Text, Date or the type of the referenced object; null if it isn't there */
    private static String valueTypeOf(final Snippet snippet, final Object value) {
        if(value instanceof Reference) {
            final Instance target = snippet.getInstance(((Reference)value).getTarget());
            return target!=null ? target.getType() : null;
        }
        return String.valueOf(Primitive.ofValue(value));
    }



    /** @return the types, in the order they first appear */
    public List<String> getTypes() {
        return new ArrayList<>(types.keySet());
    }

    /** @return how many have the type, 0 for null */
    public int count(final String type) {
        return types.getOrDefault(type, 0);
    }

    /** @return the attributes those of the type have, in the order they first appear */
    public List<String> getAttributes(final String type) {
        final Map<String, Integer> counts = attributes.get(type);
        return counts!=null ? new ArrayList<>(counts.keySet()) : Collections.<String>emptyList();
    }

    /** @return how many of the type have the attribute, 0 for nulls */
    public int count(final String type, final String attribute) {
        final Map<String, Integer> counts = attributes.get(type);
        return counts!=null ? counts.getOrDefault(attribute, 0) : 0;
    }

    /**
     * @return the value type most values of the attribute have, the first of
     *         equally many; null if it has only references to missing objects
     */
    public String getValueType(final String type, final String attribute) {
        final Map<String, Map<String, Integer>> byAttribute = valueTypes.get(type);
        final Map<String, Integer> counts = byAttribute!=null ? byAttribute.get(attribute) : null;
        if(counts == null) {
            return null;
        }
        String best = null;
        int most = 0;
        for(final Map.Entry<String, Integer> count : counts.entrySet()) {
            if(count.getValue() > most) {
                best = count.getKey();
                most = count.getValue();
            }
        }
        return best;
    }
}
