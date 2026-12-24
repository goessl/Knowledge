package knowledge;

import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import knowledge.db.KnowledgeDatabase;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.graph.Decision;
import knowledge.graph.InstanceKey;
import knowledge.graph.KnowledgeGraph;
import knowledge.graph.Merger;
import knowledge.schema.Schema;
import knowledge.schema.SchemaMigration;



/**
 * What the user works on: the schema, the evidence list and the manual merge
 * decisions of the open database.
 * <p>
 * Changes go through this class: they are written to the database first and
 * only then shown in the models, so the models always show what's stored. If
 * writing fails nothing changes. Don't modify {@link #getEvidence()} or
 * {@link #getDecisions()} directly.
 */
public class Project implements AutoCloseable {

    public static final String SCHEMA_PROPERTY = "schema";
    public static final String DATABASE_PROPERTY = "database";



    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private final ArrayListModel<Evidence> evidence = new ArrayListModel<>();
    private final ArrayListModel<Decision> decisions = new ArrayListModel<>();
    private Schema schema = Schema.EMPTY;
    private KnowledgeDatabase database = null;



    public void addPropertyChangeListener(final PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(final PropertyChangeListener listener) {
        changes.removePropertyChangeListener(listener);
    }



    /** @return the open database, null if none */
    public KnowledgeDatabase getDatabase() {
        return database;
    }

    private KnowledgeDatabase requireOpen() throws IllegalStateException {
        if(database == null) {
            throw new IllegalStateException("No database open");
        }
        return database;
    }

    public Schema getSchema() {
        return schema;
    }

    /** @return the evidence in list order, to observe; change it with this class */
    public ArrayListModel<Evidence> getEvidence() {
        return evidence;
    }

    /** @return the manual decisions, to observe; change them with this class */
    public ArrayListModel<Decision> getDecisions() {
        return decisions;
    }



    private void show(final Schema schema) {
        final Schema old = this.schema;
        this.schema = schema;
        if(!old.equals(schema)) {
            changes.firePropertyChange(SCHEMA_PROPERTY, old, schema);
        }
    }

    private void show(final KnowledgeDatabase.Content content) {
        show(content.getSchema());
        evidence.clear();
        evidence.addAll(content.getEvidence());
        showDecisions(content.getDecisions());
    }

    private void showDecisions(final List<Decision> list) {
        if(!decisions.equals(list)) {
            final List<Decision> copy = new ArrayList<>(list);
            decisions.clear();
            decisions.addAll(copy);
        }
    }

    /** Shows only the changed elements: unchanged rows keep their state. */
    private void show(final List<Evidence> list) {
        for(int i=0; i<list.size(); ++i) {
            if(list.get(i) != evidence.get(i)) {
                evidence.set(i, list.get(i));
            }
        }
    }

    /**
     * Shows the content of a database, closing the previous one.
     *
     * @param database database to own
     * @return the evidence whose type the schema hasn't got, shown without it
     * @throws SQLException if loading fails, then nothing changed; or if
     *         closing the previous database failed, then the new one is open
     */
    public List<String> open(final KnowledgeDatabase database) throws SQLException {
        final KnowledgeDatabase.Content content = database.load();
        final KnowledgeDatabase old = this.database;
        this.database = database;
        show(content);
        changes.firePropertyChange(DATABASE_PROPERTY, old, database);
        if(old != null) {
            old.close();
        }
        return content.getWarnings();
    }

    /** Closes the database, the project is empty afterwards. */
    @Override
    public void close() throws SQLException {
        final KnowledgeDatabase old = database;
        if(old == null) {
            return;
        }
        database = null;
        evidence.clear();
        decisions.clear();
        show(Schema.EMPTY);
        changes.firePropertyChange(DATABASE_PROPERTY, old, null);
        old.close();
    }



    /**
     * Replaces the schema, fitting the evidence to it.
     *
     * @see SchemaMigration#check to tell the user what loses its type
     */
    public void setSchema(final Schema newSchema) throws NullPointerException, SQLException {
        if(!newSchema.equals(schema)) {
            rewrite(newSchema, SchemaMigration.apply(newSchema, evidence));
        }
    }

    /**
     * Replaces schema and evidence at once, e.g. after renaming a type in
     * both. Objects keep their ids, so decisions stay.
     *
     * @param newSchema the schema afterwards, maybe the same
     * @param updated all evidence afterwards, in list order with the same ids;
     *        the unchanged as they were
     */
    public void rewrite(final Schema newSchema, final List<Evidence> updated)
            throws NullPointerException, IllegalArgumentException, SQLException {
        final List<Evidence> old = new ArrayList<>(evidence);
        if(updated.size() != old.size()) {
            throw new IllegalArgumentException("Different evidence");
        }
        for(int i=0; i<old.size(); ++i) {
            if(!old.get(i).getId().equals(updated.get(i).getId())) {
                throw new IllegalArgumentException("Different evidence");
            }
        }
        final List<Decision> kept = about(updated, decisions);
        requireOpen().replaceSchema(newSchema, old, updated, kept);
        show(newSchema);
        show(updated);
        showDecisions(kept);
    }

    /**
     * Appends evidence.
     *
     * @return the stored evidence, with its database id
     */
    public Evidence addEvidence(final Evidence added) throws SQLException {
        final Evidence stored = requireOpen().insert(added, evidence.size());
        evidence.add(stored);
        return stored;
    }

    /**
     * @param index index of the evidence to replace
     * @param updated new version of it, same id
     * @param idMapping old instance id to new one for the instances that
     *        survived, e.g. after renumbering; decisions follow, those about
     *        other instances of this evidence are dropped. Null if the ids
     *        didn't change.
     */
    public void setEvidence(final int index, final Evidence updated,
                            final Map<Integer, Integer> idMapping) throws SQLException {
        final Evidence old = evidence.get(index);
        if(old.equals(updated)) {
            return;
        }
        final List<Evidence> after = new ArrayList<>(evidence);
        after.set(index, updated);
        //equal objects that only changed places: nothing changed for the decisions
        final boolean changed = !old.getSnippet().equals(updated.getSnippet());
        final List<Decision> kept = about(after, idMapping!=null && changed
                ? remap(decisions, updated.getId(), idMapping) : decisions);
        evidence.set(index, requireOpen().update(old, updated, kept));
        showDecisions(kept);
    }

    /** Removes evidence with everything deduced from it. */
    public void removeEvidence(final int[] indices) throws SQLException {
        final List<Evidence> removed = new ArrayList<>();
        for(final int index : indices) {
            removed.add(evidence.get(index));
        }
        final List<Evidence> remaining = new ArrayList<>(evidence);
        ListModifications.remove(remaining, indices.clone());
        requireOpen().remove(removed, remaining); //cascades to their decisions
        ListModifications.remove(evidence, indices.clone());
        showDecisions(about(remaining, decisions));
    }

    /**
     * Moves the evidence one step, like {@link ListModifications}.
     *
     * @param indices of the evidence to move, updated to where they are then
     * @param towardsStart whether to move them up in the list, else down
     */
    public void moveEvidence(final int[] indices, final boolean towardsStart) throws SQLException {
        final List<Evidence> order = new ArrayList<>(evidence);
        final int[] moved = indices.clone();
        if(towardsStart) {
            ListModifications.moveDown(order, moved);
        } else {
            ListModifications.moveUp(order, moved);
        }
        if(!order.equals(evidence)) {
            requireOpen().reorder(order);
            show(order);
        }
        System.arraycopy(moved, 0, indices, 0, indices.length);
    }



    /**
     * @param id evidence id
     * @return the evidence, null if there is none
     */
    public Evidence getEvidence(final String id) {
        for(final Evidence e : evidence) {
            if(e.getId().equals(id)) {
                return e;
            }
        }
        return null;
    }

    /**
     * @param key instance key
     * @return the instance, null if there is none
     */
    public Instance getInstance(final InstanceKey key) {
        final Evidence e = getEvidence(key.getEvidenceId());
        return e!=null ? e.getSnippet().getInstance(key.getInstanceId()) : null;
    }

    /**
     * Adds decisions, replacing earlier ones about the same pairs.
     */
    public void decide(final Collection<Decision> added) throws SQLException {
        decide(Collections.<Decision>emptySet(), added);
    }

    /**
     * Changes decisions at once.
     *
     * @param withdrawn decisions to take back
     * @param added decisions to add, replacing earlier ones about the same pairs
     */
    public void decide(final Collection<Decision> withdrawn, final Collection<Decision> added)
            throws SQLException {
        final List<Decision> result = new ArrayList<>();
        for(final Decision old : decisions) {
            boolean replaced = withdrawn.contains(old);
            for(final Decision decision : added) {
                replaced |= old.isAboutSamePair(decision);
            }
            if(!replaced) {
                result.add(old);
            }
        }
        result.addAll(added);
        setDecisions(result);
    }

    /**
     * @param newDecisions all decisions, about existing objects and at most
     *        one per pair
     */
    public void setDecisions(final List<Decision> newDecisions) throws SQLException {
        final List<Decision> unique = new ArrayList<>(new LinkedHashSet<>(newDecisions));
        if(decisions.equals(unique)) {
            return;
        }
        final Set<Decision> withdrawn = new LinkedHashSet<>(decisions);
        withdrawn.removeAll(unique);
        final Set<Decision> added = new LinkedHashSet<>(unique);
        added.removeAll(decisions);
        requireOpen().changeDecisions(withdrawn, added);
        showDecisions(unique);
    }

    /** @return the decisions about instances in the evidence */
    private static List<Decision> about(final List<Evidence> evidence,
                                        final Collection<Decision> decisions) {
        final Set<InstanceKey> keys = new HashSet<>();
        for(final Evidence e : evidence) {
            for(final Instance instance : e.getSnippet().getInstances()) {
                keys.add(new InstanceKey(e.getId(), instance.getId()));
            }
        }
        final List<Decision> result = new ArrayList<>();
        for(final Decision decision : decisions) {
            if(keys.contains(decision.getFirst()) && keys.contains(decision.getSecond())) {
                result.add(decision);
            }
        }
        return result;
    }

    private static InstanceKey remap(final InstanceKey key, final String evidenceId,
                                     final Map<Integer, Integer> idMapping) {
        if(!key.getEvidenceId().equals(evidenceId)) {
            return key;
        }
        final Integer id = idMapping.get(key.getInstanceId());
        return id!=null ? new InstanceKey(evidenceId, id) : null;
    }

    /** @return the decisions following the instances of one evidence to their new ids */
    private static List<Decision> remap(final Collection<Decision> decisions, final String evidenceId,
                                        final Map<Integer, Integer> idMapping) {
        final List<Decision> result = new ArrayList<>();
        for(final Decision decision : decisions) {
            final InstanceKey first = remap(decision.getFirst(), evidenceId, idMapping);
            final InstanceKey second = remap(decision.getSecond(), evidenceId, idMapping);
            if(first!=null && second!=null && !first.equals(second)) {
                result.add(new Decision(decision.getKind(), first, second));
            }
        }
        return result;
    }

    public KnowledgeGraph merge() {
        return Merger.merge(schema, Collections.unmodifiableList(evidence), decisions);
    }
}
