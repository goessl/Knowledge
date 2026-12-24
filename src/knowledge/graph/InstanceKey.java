package knowledge.graph;

import java.util.Objects;



/**
 * Globally unique, stable address of an instance: evidence id and the
 * instance id within that evidence.
 */
public final class InstanceKey implements Comparable<InstanceKey> {

    private final String evidenceId;
    private final int instanceId;



    public InstanceKey(final String evidenceId, final int instanceId)
            throws NullPointerException {
        this.evidenceId = Objects.requireNonNull(evidenceId);
        this.instanceId = instanceId;
    }



    public String getEvidenceId() {
        return evidenceId;
    }

    public int getInstanceId() {
        return instanceId;
    }



    @Override
    public int compareTo(final InstanceKey other) {
        final int c = evidenceId.compareTo(other.evidenceId);
        return c!=0 ? c : Integer.compare(instanceId, other.instanceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(evidenceId, instanceId);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final InstanceKey other = (InstanceKey)obj;
        return instanceId == other.instanceId
                && evidenceId.equals(other.evidenceId);
    }

    @Override
    public String toString() {
        return evidenceId + "#" + instanceId;
    }
}
