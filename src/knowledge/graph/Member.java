package knowledge.graph;

import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;



/**
 * An instance of one evidence that went into an {@link Entity}.
 */
public final class Member {

    private final Evidence evidence;
    private final Instance instance;
    private final InstanceKey key;



    Member(final Evidence evidence, final Instance instance) {
        this.evidence = evidence;
        this.instance = instance;
        this.key = new InstanceKey(evidence.getId(), instance.getId());
    }



    public Evidence getEvidence() {
        return evidence;
    }

    public Instance getInstance() {
        return instance;
    }

    public InstanceKey getKey() {
        return key;
    }



    @Override
    public String toString() {
        return evidence + " #" + instance.getId();
    }
}
