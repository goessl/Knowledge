package knowledge.evidence;



/**
 * Value of a reference: the id of another object ({@link Instance}) of the
 * same {@link Snippet}.
 */
public final class Reference {

    private final int target;



    public Reference(final int target) {
        this.target = target;
    }



    public int getTarget() {
        return target;
    }



    @Override
    public int hashCode() {
        return Integer.hashCode(target);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof Reference && ((Reference)obj).target == target;
    }

    @Override
    public String toString() {
        return "#" + target;
    }
}
