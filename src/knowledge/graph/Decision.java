package knowledge.graph;

import java.util.Objects;



/**
 * A manual statement about two instances, overriding the automatic merging:
 * they are the same (merged even if their values conflict) or distinct
 * (never merged automatically).
 *
 * Immutable and symmetric: (a, b) equals (b, a).
 */
public final class Decision {

    public enum Kind {
        SAME("same"),
        DISTINCT("distinct");

        private final String keyword;

        private Kind(final String keyword) {
            this.keyword = keyword;
        }

        public String getKeyword() {
            return keyword;
        }

        public static Kind of(final String keyword) {
            for(final Kind kind : values()) {
                if(kind.keyword.equals(keyword)) {
                    return kind;
                }
            }
            return null;
        }
    }



    private final Kind kind;
    private final InstanceKey first, second;



    /**
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if both keys are equal
     */
    public Decision(final Kind kind, final InstanceKey a, final InstanceKey b)
            throws NullPointerException, IllegalArgumentException {
        this.kind = Objects.requireNonNull(kind);
        if(Objects.requireNonNull(a).equals(Objects.requireNonNull(b))) {
            throw new IllegalArgumentException("Decision about a single object");
        }
        final boolean ordered = a.compareTo(b) < 0;
        this.first = ordered ? a : b;
        this.second = ordered ? b : a;
    }



    public Kind getKind() {
        return kind;
    }

    public InstanceKey getFirst() {
        return first;
    }

    public InstanceKey getSecond() {
        return second;
    }

    /**
     * @return whether this decision is about the same pair as the other one,
     *         whatever its kind
     */
    public boolean isAboutSamePair(final Decision other) {
        return first.equals(other.first) && second.equals(other.second);
    }



    @Override
    public int hashCode() {
        return Objects.hash(kind, first, second);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Decision other = (Decision)obj;
        return kind==other.kind && isAboutSamePair(other);
    }

    @Override
    public String toString() {
        return kind.getKeyword() + "(" + first + ", " + second + ")";
    }
}
