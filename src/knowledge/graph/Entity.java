package knowledge.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import knowledge.evidence.Evidence;



/**
 * A node of the knowledge graph: the objects of all evidence that describe the
 * same thing, merged.
 */
public final class Entity {

    private final String type;
    private final List<String> attributes;
    private final List<Member> members;
    private final List<List<StatedValue>> values;
    /** per attribute: the referenced entities, with the evidence stating so */
    private final List<Map<Entity, List<Evidence>>> references = new ArrayList<>();



    Entity(final String type, final List<String> attributes,
           final List<Member> members, final List<List<StatedValue>> values) {
        this.type = type;
        this.attributes = Collections.unmodifiableList(attributes);
        this.members = Collections.unmodifiableList(members);
        this.values = values;
        for(int i=0; i<attributes.size(); ++i) {
            references.add(new LinkedHashMap<>());
        }
    }

    void addReference(final int attribute, final Entity target, final Evidence evidence) {
        final List<Evidence> stating = references.get(attribute).computeIfAbsent(target, k -> new ArrayList<>());
        if(!stating.contains(evidence)) {
            stating.add(evidence);
        }
    }



    /** @return the type name of the objects */
    public String getType() {
        return type;
    }

    /**
     * @return the attributes of the object type, then those the members
     *         have besides, in the order they appear; the indices of the
     *         other methods
     */
    public List<String> getAttributes() {
        return attributes;
    }

    /**
     * @param attribute nullable attribute name
     * @return its index, -1 if the entity hasn't got it
     */
    public int indexOf(final String attribute) {
        return attributes.indexOf(attribute);
    }

    /**
     * @return the merged objects, in evidence order, never empty
     */
    public List<Member> getMembers() {
        return members;
    }

    /**
     * @return key of the first member, an id that is as stable as possible
     */
    public InstanceKey getKey() {
        return members.get(0).getKey();
    }

    /**
     * @param attribute attribute index
     * @return distinct String and LocalDate values, more than one means the
     *         evidence conflicts (only after manual merges), empty if
     *         unknown or a reference
     */
    public List<StatedValue> getValues(final int attribute) {
        return Collections.unmodifiableList(values.get(attribute));
    }

    /**
     * @param attribute nullable attribute name
     * @return its values, empty if the entity hasn't got it
     */
    public List<StatedValue> getValues(final String attribute) {
        final int index = indexOf(attribute);
        return index>=0 ? getValues(index) : Collections.<StatedValue>emptyList();
    }

    /**
     * @param attribute attribute index
     * @return the referenced entity, the first one if the evidence
     *         conflicts, null if unknown or not a reference
     */
    public Entity getReference(final int attribute) {
        final List<Entity> targets = getReferences(attribute);
        return targets.isEmpty() ? null : targets.get(0);
    }

    /**
     * @param attribute nullable attribute name
     * @return the referenced entity, null if unknown or not a reference
     */
    public Entity getReference(final String attribute) {
        final int index = indexOf(attribute);
        return index>=0 ? getReference(index) : null;
    }

    /**
     * @param attribute attribute index
     * @return the referenced entities: one, more than one only after manual
     *         merges of what refers to different things, empty if unknown
     */
    public List<Entity> getReferences(final int attribute) {
        return new ArrayList<>(references.get(attribute).keySet());
    }

    /**
     * @param attribute attribute index
     * @param target one of its {@link #getReferences}
     * @return the evidence stating this reference
     */
    public List<Evidence> getReferenceEvidence(final int attribute, final Entity target) {
        return Collections.unmodifiableList(references.get(attribute).get(target));
    }

    public boolean hasConflict(final int attribute) {
        return values.get(attribute).size()>1 || references.get(attribute).size()>1;
    }

    public boolean hasConflict() {
        for(int i=0; i<values.size(); ++i) {
            if(hasConflict(i)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return distinct evidence of the members, in order
     */
    public List<Evidence> getEvidence() {
        final Set<Evidence> evidence = new LinkedHashSet<>();
        for(final Member member : members) {
            evidence.add(member.getEvidence());
        }
        return new ArrayList<>(evidence);
    }

    public boolean contains(final String evidenceId) {
        for(final Member member : members) {
            if(member.getEvidence().getId().equals(evidenceId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the String and LocalDate values in attribute order, conflicts
     *         joined by '|', maybe empty
     */
    public String getLabel() {
        final StringJoiner joiner = new StringJoiner(" ");
        for(int i=0; i<values.size(); ++i) {
            final List<StatedValue> list = values.get(i);
            if(!list.isEmpty()) {
                final StringJoiner alternatives = new StringJoiner("|");
                for(final StatedValue value : list) {
                    alternatives.add(value.toString());
                }
                joiner.add(alternatives.toString());
            }
        }
        return joiner.toString();
    }

    @Override
    public String toString() {
        final String label = getLabel();
        return type + (label.isEmpty() ? "" : ": " + label);
    }
}
