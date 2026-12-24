package knowledge.graph;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;



/**
 * The result of stitching all snippets: merged entities connected by
 * references.
 */
public final class KnowledgeGraph {

    public static final KnowledgeGraph EMPTY =
            new KnowledgeGraph(Collections.<Entity>emptyList(), 0, 0);



    private final List<Entity> entities;
    private final Map<InstanceKey, Entity> byKey = new HashMap<>();
    private final int instanceCount, evidenceCount;



    KnowledgeGraph(final List<Entity> entities,
                   final int instanceCount, final int evidenceCount) {
        this.entities = Collections.unmodifiableList(entities);
        this.instanceCount = instanceCount;
        this.evidenceCount = evidenceCount;
        for(final Entity entity : entities) {
            for(final Member member : entity.getMembers()) {
                byKey.put(member.getKey(), entity);
            }
        }
    }



    public List<Entity> getEntities() {
        return entities;
    }

    /**
     * @param key instance key
     * @return the entity the instance was merged into, null if unknown
     */
    public Entity getEntity(final InstanceKey key) {
        return byKey.get(key);
    }

    /**
     * @return number of instances in all evidence
     */
    public int getInstanceCount() {
        return instanceCount;
    }

    public int getEvidenceCount() {
        return evidenceCount;
    }
}
