package knowledge.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Snippet;
import knowledge.ink.Ink;



/**
 * Types and attributes renamed in the schema editor, to rename them in what
 * has them too: in objects for object types, in evidence for evidence types.
 * All renames happen at once, so names can be swapped. Object ids stay, so
 * do manual decisions.
 * <p>
 * Immutable.
 */
public final class Renaming {

    public static final Renaming NONE = new Renaming(
            Collections.<String, String>emptyMap(), Collections.<String, Map<String, String>>emptyMap());

    /** old type name to new one */
    private final Map<String, String> types;
    /** old type name to old attribute name to new one */
    private final Map<String, Map<String, String>> attributes;



    /**
     * @param types old type name to new one, unchanged ones are left out
     * @param attributes old type name to old attribute name to new one,
     *        unchanged ones are left out
     */
    public Renaming(final Map<String, String> types,
                    final Map<String, Map<String, String>> attributes) {
        final Map<String, String> typeCopy = new LinkedHashMap<>();
        for(final Map.Entry<String, String> entry : types.entrySet()) {
            if(!entry.getKey().equals(entry.getValue())) {
                typeCopy.put(entry.getKey(), Objects.requireNonNull(entry.getValue()));
            }
        }
        final Map<String, Map<String, String>> attributeCopy = new LinkedHashMap<>();
        for(final Map.Entry<String, Map<String, String>> entry : attributes.entrySet()) {
            final Map<String, String> renamed = new LinkedHashMap<>();
            for(final Map.Entry<String, String> attribute : entry.getValue().entrySet()) {
                if(!attribute.getKey().equals(attribute.getValue())) {
                    renamed.put(attribute.getKey(), Objects.requireNonNull(attribute.getValue()));
                }
            }
            if(!renamed.isEmpty()) {
                attributeCopy.put(entry.getKey(), Collections.unmodifiableMap(renamed));
            }
        }
        this.types = Collections.unmodifiableMap(typeCopy);
        this.attributes = Collections.unmodifiableMap(attributeCopy);
    }



    public boolean isEmpty() {
        return types.isEmpty() && attributes.isEmpty();
    }

    /** @return the type's new name, the old one if it isn't renamed */
    public String type(final String oldName) {
        return types.getOrDefault(oldName, oldName);
    }

    /** @return the attribute's new name, the old one if it isn't renamed */
    public String attribute(final String oldType, final String oldAttribute) {
        final Map<String, String> renamed = attributes.get(oldType);
        return renamed!=null ? renamed.getOrDefault(oldAttribute, oldAttribute) : oldAttribute;
    }

    /** @return e.g. "type Occupation → Profession", "Person.religion → confession" */
    public List<String> describe() {
        final List<String> result = new ArrayList<>();
        for(final Map.Entry<String, String> entry : types.entrySet()) {
            result.add("type " + entry.getKey() + " → " + entry.getValue());
        }
        for(final Map.Entry<String, Map<String, String>> entry : attributes.entrySet()) {
            for(final Map.Entry<String, String> attribute : entry.getValue().entrySet()) {
                result.add(entry.getKey() + "." + attribute.getKey() + " → " + attribute.getValue());
            }
        }
        return result;
    }



    /** @return the values with the attributes renamed, null if two get the same name */
    private Map<String, Object> rename(final String type, final Map<String, Object> values) {
        final Map<String, String> renamed = attributes.get(type);
        if(renamed == null) {
            return values;
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        for(final Map.Entry<String, Object> value : values.entrySet()) {
            if(result.put(renamed.getOrDefault(value.getKey(), value.getKey()), value.getValue()) != null) {
                return null;
            }
        }
        return result;
    }

    /** @return whether something of what has the type and values is renamed */
    private boolean affects(final String type, final Map<String, Object> values) {
        if(types.containsKey(type)) {
            return true;
        }
        final Map<String, String> renamed = attributes.get(type);
        if(renamed != null) {
            for(final String attribute : values.keySet()) {
                if(renamed.containsKey(attribute)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @return the object renamed, the object itself if nothing is renamed in it
     * @throws IllegalArgumentException if two attributes would get the same name
     */
    public Instance apply(final Instance instance) throws IllegalArgumentException {
        if(!affects(instance.getType(), instance.getValues())) {
            return instance;
        }
        final Map<String, Object> values = rename(instance.getType(), instance.getValues());
        if(values == null) {
            throw new IllegalArgumentException("#" + instance.getId() + " would have an attribute twice");
        }
        final Map<String, Ink> ink = new LinkedHashMap<>(); //values have unique names: so has ink
        for(final Map.Entry<String, Ink> entry : instance.getInk().entrySet()) {
            ink.put(attribute(instance.getType(), entry.getKey()), entry.getValue());
        }
        return new Instance(instance.getId(), type(instance.getType()), values, ink);
    }

    /**
     * @return the objects renamed, the snippet itself if nothing is renamed
     * @throws IllegalArgumentException if two attributes would get the same name
     */
    public Snippet apply(final Snippet snippet) throws IllegalArgumentException {
        boolean changed = false;
        final List<Instance> result = new ArrayList<>();
        for(final Instance instance : snippet.getInstances()) {
            final Instance renamed = apply(instance);
            changed |= renamed != instance;
            result.add(renamed);
        }
        return changed ? new Snippet(result) : snippet;
    }

    /**
     * Renames the evidence's own type and values, not its objects.
     *
     * @return the evidence renamed, the evidence itself if nothing is renamed
     * @throws IllegalArgumentException if two attributes would get the same name
     */
    public Evidence applyToType(final Evidence evidence) throws IllegalArgumentException {
        if(evidence.getType()==null || !affects(evidence.getType(), evidence.getValues())) {
            return evidence;
        }
        final Map<String, Object> values = rename(evidence.getType(), evidence.getValues());
        if(values == null) {
            throw new IllegalArgumentException(evidence + " would have an attribute twice");
        }
        return evidence.withType(type(evidence.getType()), values);
    }

    /** @return the number of objects with something renamed */
    public int countObjects(final List<Evidence> evidence) {
        int count = 0;
        for(final Evidence e : evidence) {
            for(final Instance instance : e.getSnippet().getInstances()) {
                count += affects(instance.getType(), instance.getValues()) ? 1 : 0;
            }
        }
        return count;
    }

    /** @return the number of evidence with something of its type renamed */
    public int countEvidence(final List<Evidence> evidence) {
        int count = 0;
        for(final Evidence e : evidence) {
            count += e.getType()!=null && affects(e.getType(), e.getValues()) ? 1 : 0;
        }
        return count;
    }

    /**
     * @return the objects that would have an attribute twice, e.g. "Taufe
     *         12: #3 Person", empty if there are none
     */
    public List<String> getObjectClashes(final List<Evidence> evidence) {
        final List<String> clashes = new ArrayList<>();
        for(final Evidence e : evidence) {
            for(final Instance instance : e.getSnippet().getInstances()) {
                if(rename(instance.getType(), instance.getValues()) == null) {
                    clashes.add(e + ": #" + instance.getId() + " " + instance.getType());
                }
            }
        }
        return clashes;
    }

    /** @return the evidence that would have an attribute twice, e.g. "a.jpg: ChurchRecord" */
    public List<String> getEvidenceClashes(final List<Evidence> evidence) {
        final List<String> clashes = new ArrayList<>();
        for(final Evidence e : evidence) {
            if(e.getType()!=null && rename(e.getType(), e.getValues()) == null) {
                clashes.add(e + ": " + e.getType());
            }
        }
        return clashes;
    }

    @Override
    public String toString() {
        return describe().toString();
    }
}
