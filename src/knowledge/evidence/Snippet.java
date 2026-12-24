package knowledge.evidence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;



/**
 * The objects deduced from one evidence, a small graph of {@link Instance}s
 * connected by {@link Reference}s: the snippet of the knowledge graph the
 * evidence states on its own.
 * <p>
 * Immutable, ids are unique.
 */
public final class Snippet {

    public static final Snippet EMPTY = new Snippet(Collections.<Instance>emptyList());



    private final List<Instance> instances;



    /**
     * @param instances objects with unique ids
     * @throws IllegalArgumentException if ids are not unique
     */
    public Snippet(final List<Instance> instances)
            throws NullPointerException, IllegalArgumentException {
        final Set<Integer> ids = new HashSet<>();
        for(final Instance instance : instances) {
            if(!ids.add(Objects.requireNonNull(instance).getId())) {
                throw new IllegalArgumentException("Two objects #" + instance.getId());
            }
        }
        this.instances = Collections.unmodifiableList(new ArrayList<>(instances));
    }



    /** @return the objects, in their order */
    public List<Instance> getInstances() {
        return instances;
    }

    /**
     * @param id object id
     * @return the object, null if there is none
     */
    public Instance getInstance(final int id) {
        for(final Instance instance : instances) {
            if(instance.getId() == id) {
                return instance;
            }
        }
        return null;
    }

    public int size() {
        return instances.size();
    }

    public boolean isEmpty() {
        return instances.isEmpty();
    }

    /**
     * @return old id to new id when numbering the objects 1, 2, 3, … in
     *         their order
     */
    public Map<Integer, Integer> renumbering() {
        final Map<Integer, Integer> ids = new LinkedHashMap<>();
        for(int i=0; i<instances.size(); ++i) {
            ids.put(instances.get(i).getId(), i + 1);
        }
        return ids;
    }

    /**
     * @return the objects numbered 1, 2, 3, … in their order, references
     *         follow (dangling ones are dropped)
     */
    public Snippet renumbered() {
        final Map<Integer, Integer> ids = renumbering();
        final List<Instance> result = new ArrayList<>();
        for(final Instance instance : instances) {
            final Map<String, Object> values = new LinkedHashMap<>();
            for(final Map.Entry<String, Object> entry : instance.getValues().entrySet()) {
                Object value = entry.getValue();
                if(value instanceof Reference) {
                    final Integer target = ids.get(((Reference)value).getTarget());
                    value = target!=null ? new Reference(target) : null;
                }
                values.put(entry.getKey(), value);
            }
            result.add(new Instance(ids.get(instance.getId()), instance.getType(), values, instance.getInk()));
        }
        return new Snippet(result);
    }



    @Override
    public int hashCode() {
        return instances.hashCode();
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        return instances.equals(((Snippet)obj).instances);
    }

    @Override
    public String toString() {
        return instances.toString();
    }
}
