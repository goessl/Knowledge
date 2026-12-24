package knowledge.graph;

import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import knowledge.evidence.Evidence;
import knowledge.evidence.Instance;
import knowledge.evidence.Reference;
import knowledge.schema.Type;
import knowledge.schema.Attribute;
import knowledge.schema.Schema;



/**
 * Stitches the snippets of all evidence into one {@link KnowledgeGraph}.
 *
 * <p>Every object starts as its own group. Groups are merged by
 * unification, as with feature structures: all attributes are single valued
 * and missing means unknown, so two groups of the same type are compatible
 * if no attribute has different known text or date values. References
 * are followed: if two persons are the same, their births are the same too,
 * so merging two groups also merges the groups their references point to, and
 * fails if those conflict.</p>
 *
 * <p>Types and attributes are matched by name: the schema's object types only
 * give their order, objects may have any.</p>
 *
 * <p>Automatic merges, repeated until nothing changes:</p>
 * <ul>
 * <li>Candidates are groups of the same type agreeing on at least one known
 *     text or date value of an attribute (empty strings don't count as
 *     agreement).</li>
 * <li>They have to be compatible, including everything their references
 *     pull along.</li>
 * <li>Objects of the same evidence are never merged: if the user meant one
 *     object, they would have used one.</li>
 * <li>{@link Decision.Kind#DISTINCT} decisions are respected.</li>
 * <li>Ambiguity is avoided: a group compatible with two candidates that
 *     conflict with each other (e.g. "Huber" with "Paul Huber" and
 *     "Maria Huber") isn't merged at all.</li>
 * </ul>
 *
 * <p>{@link Decision.Kind#SAME} decisions are applied first and always: such
 * merges keep conflicting values side by side, for the user to judge the
 * evidence. Where automatic merges exclude each other, the earlier evidence
 * wins.</p>
 *
 * <p>Strings are compared ignoring case and surrounding/repeated
 * whitespace.</p>
 */
public final class Merger {

    private static final String[] NO_VALUES = new String[0];
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final String EMPTY_STRING_KEY = "s:";



    /** State of a union-find root. Immutable, so undoing a union is cheap. */
    private static final class Group {
        final int typeIndex;
        /** Per attribute of the type: distinct normalized values. */
        final String[][] values;
        /** Per attribute of the type: a node of the referenced group, -1 if unknown. */
        final int[] references;
        final int[] members;
        final BitSet evidence;

        Group(final int typeIndex, final String[][] values,
              final int[] references, final int[] members,
              final BitSet evidence) {
            this.typeIndex = typeIndex;
            this.values = values;
            this.references = references;
            this.members = members;
            this.evidence = evidence;
        }
    }

    private static final class Undo {
        final int root, absorbed;
        final Group rootGroup, absorbedGroup;

        Undo(final int root, final Group rootGroup,
             final int absorbed, final Group absorbedGroup) {
            this.root = root;
            this.rootGroup = rootGroup;
            this.absorbed = absorbed;
            this.absorbedGroup = absorbedGroup;
        }
    }



    private final Schema schema;
    /** The types of the objects, by type index. */
    private final List<String> typeNames = new ArrayList<>();
    /** Per type index: the attributes, the object type's first, then as they appear. */
    private final List<List<String>> attributes = new ArrayList<>();
    private final int evidenceCount;
    private final List<Member> nodes = new ArrayList<>();
    private final Map<InstanceKey, Integer> nodeByKey = new HashMap<>();
    /** Per node and attribute: the referenced node as stated, -1 if none. */
    private final int[][] nodeReferences;

    private final int[] parent;
    private final Group[] groups;
    private final ArrayDeque<Undo> trail = new ArrayDeque<>();

    private final List<int[]> same = new ArrayList<>();
    private final Map<Integer, Set<Integer>> distinct = new HashMap<>();



    private Merger(final Schema schema, final List<Evidence> evidence,
                   final Collection<Decision> decisions) {
        this.schema = schema;
        evidenceCount = evidence.size();

        //nodes, their types and attributes
        final Map<String, Integer> typeIndices = new HashMap<>();
        final List<Set<String>> known = new ArrayList<>();
        final List<Integer> nodeEvidence = new ArrayList<>();
        final List<Integer> nodeTypes = new ArrayList<>();
        for(int e=0; e<evidence.size(); ++e) {
            final Evidence ev = evidence.get(e);
            for(final Instance instance : ev.getSnippet().getInstances()) {
                Integer typeIndex = typeIndices.get(instance.getType());
                if(typeIndex == null) {
                    typeIndex = typeNames.size();
                    typeIndices.put(instance.getType(), typeIndex);
                    typeNames.add(instance.getType());
                    final List<String> names = new ArrayList<>();
                    final Type objectType = schema.getObjectType(instance.getType());
                    if(objectType != null) {
                        for(final Attribute attribute : objectType.getAttributes()) {
                            names.add(attribute.getName());
                        }
                    }
                    attributes.add(names);
                    known.add(new HashSet<>(names));
                }
                for(final String attribute : instance.getValues().keySet()) {
                    if(known.get(typeIndex).add(attribute)) {
                        attributes.get(typeIndex).add(attribute);
                    }
                }
                final Member member = new Member(ev, instance);
                nodeByKey.put(member.getKey(), nodes.size());
                nodes.add(member);
                nodeEvidence.add(e);
                nodeTypes.add(typeIndex);
            }
        }

        //initial groups
        final int n = nodes.size();
        parent = new int[n];
        groups = new Group[n];
        nodeReferences = new int[n][];
        for(int i=0; i<n; ++i) {
            final Member member = nodes.get(i);
            final int typeIndex = nodeTypes.get(i);
            final List<String> names = attributes.get(typeIndex);
            final String[][] values = new String[names.size()][];
            final int[] references = new int[names.size()];
            for(int f=0; f<names.size(); ++f) {
                final Object value = member.getInstance().get(names.get(f));
                values[f] = NO_VALUES;
                references[f] = -1;
                if(value instanceof Reference) {
                    final Integer target = nodeByKey.get(new InstanceKey(
                            member.getEvidence().getId(),
                            ((Reference)value).getTarget()));
                    if(target != null) {
                        references[f] = target;
                    }
                } else if(value != null) {
                    values[f] = new String[]{normalize(value)};
                }
            }
            final BitSet evidenceSet = new BitSet();
            evidenceSet.set(nodeEvidence.get(i));
            parent[i] = i;
            groups[i] = new Group(typeIndex, values, references,
                    new int[]{i}, evidenceSet);
            nodeReferences[i] = references;
        }

        //decisions about known objects of the same type
        for(final Decision decision : decisions) {
            final Integer a = nodeByKey.get(decision.getFirst());
            final Integer b = nodeByKey.get(decision.getSecond());
            if(a==null || b==null
                    || groups[a].typeIndex!=groups[b].typeIndex) {
                continue;
            }
            if(decision.getKind() == Decision.Kind.SAME) {
                same.add(new int[]{a, b});
            } else {
                distinct.computeIfAbsent(a, k -> new HashSet<>()).add(b);
                distinct.computeIfAbsent(b, k -> new HashSet<>()).add(a);
            }
        }
    }



    /**
     * @param schema its object types give the order of the attributes
     * @param evidence all evidence
     * @param decisions manual decisions, unknown objects are ignored
     * @return the stitched graph
     */
    public static KnowledgeGraph merge(final Schema schema,
                                       final List<Evidence> evidence,
                                       final Collection<Decision> decisions) {
        final Merger merger = new Merger(schema, evidence, decisions);
        merger.run();
        return merger.build();
    }

    /**
     * @param value String or LocalDate
     * @return comparison key, strings ignore case and whitespace differences
     */
    static String normalize(final Object value) {
        if(value instanceof String) {
            final String nfc = Normalizer.normalize((String)value, Normalizer.Form.NFC);
            return "s:" + WHITESPACE.matcher(nfc.trim()).replaceAll(" ")
                                    .toLowerCase(Locale.ROOT);
        }
        return "d:" + value;
    }



    //union-find without path compression, so unions can be undone
    private int find(int node) {
        while(parent[node] != node) {
            node = parent[node];
        }
        return node;
    }

    private static boolean intersects(final String[] a, final String[] b) {
        for(final String x : a) {
            for(final String y : b) {
                if(x.equals(y)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String[] union(final String[] a, final String[] b) {
        if(b.length == 0) {
            return a;
        }
        if(a.length == 0) {
            return b;
        }
        final List<String> result = new ArrayList<>(Arrays.asList(a));
        for(final String y : b) {
            if(!result.contains(y)) {
                result.add(y);
            }
        }
        return result.size()==a.length ? a : result.toArray(new String[result.size()]);
    }

    private boolean violatesDistinct(final Group group, final int otherRoot) {
        for(final int member : group.members) {
            final Set<Integer> others = distinct.get(member);
            if(others != null) {
                for(final int other : others) {
                    if(find(other) == otherRoot) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean compatible(final int a, final Group ga,
                               final int b, final Group gb) {
        if(ga.evidence.intersects(gb.evidence)) {
            return false;
        }
        for(int f=0; f<ga.values.length; ++f) {
            if(ga.values[f].length>0 && gb.values[f].length>0
                    && !intersects(ga.values[f], gb.values[f])) {
                return false;
            }
        }
        return !areDistinct(a, ga, b, gb);
    }

    /** @return whether a decision keeps them apart */
    private boolean areDistinct(final int a, final Group ga,
                                final int b, final Group gb) {
        return ga.members.length <= gb.members.length
               ? violatesDistinct(ga, b)
               : violatesDistinct(gb, a);
    }

    private static Group combine(final Group ga, final Group gb,
                                 final ArrayDeque<int[]> work) {
        final int attributeCount = ga.values.length;
        final String[][] values = new String[attributeCount][];
        final int[] references = new int[attributeCount];
        for(int f=0; f<attributeCount; ++f) {
            values[f] = union(ga.values[f], gb.values[f]);
            final int ra = ga.references[f], rb = gb.references[f];
            if(ra < 0) {
                references[f] = rb;
            } else {
                references[f] = ra;
                if(rb >= 0) {
                    work.push(new int[]{ra, rb}); //same thing, same parts
                }
            }
        }
        final int[] members = Arrays.copyOf(ga.members, ga.members.length + gb.members.length);
        System.arraycopy(gb.members, 0, members, ga.members.length, gb.members.length);
        final BitSet evidence = (BitSet)ga.evidence.clone();
        evidence.or(gb.evidence);
        return new Group(ga.typeIndex, values, references, members, evidence);
    }

    /**
     * Unifies two groups and everything their references pull along.
     *
     * @param force merge even if conflicting; groups pulled along still stay
     *        apart if of different types or distinct by decision
     * @return whether it succeeded; on failure nothing changed, on success
     *         the changes are on the trail
     */
    private boolean unify(final int a0, final int b0, final boolean force) {
        final int mark = trail.size();
        final ArrayDeque<int[]> work = new ArrayDeque<>();
        work.push(new int[]{a0, b0});
        boolean seed = true;
        while(!work.isEmpty()) {
            final int[] pair = work.pop();
            int a = find(pair[0]), b = find(pair[1]);
            if(a == b) {
                continue;
            }
            Group ga = groups[a], gb = groups[b];
            final boolean sameType = ga.typeIndex == gb.typeIndex;
            if(force && !seed && (!sameType || areDistinct(a, ga, b, gb))) {
                continue; //stays apart, the entity shows both references
            }
            if(!sameType || (!force && !compatible(a, ga, b, gb))) {
                rollback(mark);
                return false;
            }
            seed = false;
            if(ga.members.length < gb.members.length) { //union by size
                final int t = a;
                a = b;
                b = t;
                final Group tg = ga;
                ga = gb;
                gb = tg;
            }
            trail.push(new Undo(a, ga, b, gb));
            groups[a] = combine(ga, gb, work);
            groups[b] = null;
            parent[b] = a;
        }
        return true;
    }

    private void rollback(final int mark) {
        while(trail.size() > mark) {
            final Undo undo = trail.pop();
            parent[undo.absorbed] = undo.absorbed;
            groups[undo.absorbed] = undo.absorbedGroup;
            groups[undo.root] = undo.rootGroup;
        }
    }

    private boolean tentative(final int a, final int b) {
        final int mark = trail.size();
        final boolean ok = unify(a, b, false);
        rollback(mark);
        return ok;
    }

    private boolean commit(final int a, final int b, final boolean force) {
        final boolean ok = unify(a, b, force);
        trail.clear();
        return ok;
    }



    private void run() {
        for(final int[] pair : same) {
            commit(pair[0], pair[1], true);
        }
        while(autoMergeRound()) {
            //until nothing changes
        }
    }

    private static long pairId(final int a, final int b) {
        return a<b ? ((long)a<<32) | b : ((long)b<<32) | a;
    }

    /**
     * Results of tentative merges by {@link #pairId}: open addressing over
     * primitives. A HashMap of Longs is slow here, Long.hashCode of a pair
     * is a^b and collides all the time.
     */
    private static final class PairResults {
        private long[] keys = new long[1024];
        /** 0 untested, 1 incompatible, 2 compatible */
        private byte[] results = new byte[1024];
        private int size = 0;

        private int slot(final long key, final long[] in) {
            long h = key * 0x9E3779B97F4A7C15L;
            int i = (int)(h ^ (h >>> 29)) & (in.length - 1);
            while(in[i]!=0 && in[i]!=key + 1) { //keys are stored + 1: 0 marks free
                i = (i + 1) & (in.length - 1);
            }
            return i;
        }

        /** @return null if untested */
        Boolean get(final long key) {
            final int i = slot(key, keys);
            return results[i]==0 ? null : results[i]==2;
        }

        void put(final long key, final boolean compatible) {
            if(2 * (size + 1) > keys.length) {
                final long[] oldKeys = keys;
                final byte[] oldResults = results;
                keys = new long[oldKeys.length * 2];
                results = new byte[oldKeys.length * 2];
                for(int i=0; i<oldKeys.length; ++i) {
                    if(oldKeys[i] != 0) {
                        final int j = slot(oldKeys[i] - 1, keys);
                        keys[j] = oldKeys[i];
                        results[j] = oldResults[i];
                    }
                }
            }
            final int i = slot(key, keys);
            if(keys[i] == 0) {
                keys[i] = key + 1;
                ++size;
            }
            results[i] = (byte)(compatible ? 2 : 1);
        }
    }

    @FunctionalInterface
    private interface PairTest {
        void test(int a, int b);
    }

    /**
     * Tests the pairs of groups that may fit: a value shared by many, e.g. a
     * religion, would give millions of pairs. So a big bucket is split by
     * another attribute: groups with different values of it can't fit, those
     * without one may fit any.
     *
     * @param bucket roots of one type
     */
    private void pairs(final List<Integer> bucket, final PairTest test) {
        int split = -1, most = 1;
        if(bucket.size() > 32) {
            for(int f=0; f<groups[bucket.get(0)].values.length; ++f) {
                final Set<String> distinctValues = new HashSet<>();
                for(final int a : bucket) {
                    if(groups[a].values[f].length == 1) {
                        distinctValues.add(groups[a].values[f][0]);
                    }
                }
                if(distinctValues.size() > most) {
                    split = f;
                    most = distinctValues.size();
                }
            }
        }
        if(split < 0) {
            for(int i=0; i<bucket.size(); ++i) {
                for(int j=i+1; j<bucket.size(); ++j) {
                    test.test(bucket.get(i), bucket.get(j));
                }
            }
            return;
        }
        final Map<String, List<Integer>> byValue = new LinkedHashMap<>();
        final List<Integer> open = new ArrayList<>(); //no or several values
        for(final int a : bucket) {
            final String[] values = groups[a].values[split];
            if(values.length == 1) {
                byValue.computeIfAbsent(values[0], k -> new ArrayList<>()).add(a);
            } else {
                open.add(a);
            }
        }
        for(final List<Integer> part : byValue.values()) {
            pairs(part, test);
        }
        for(int i=0; i<open.size(); ++i) {
            for(int j=i+1; j<open.size(); ++j) {
                test.test(open.get(i), open.get(j));
            }
            for(final List<Integer> part : byValue.values()) {
                for(final int b : part) {
                    test.test(open.get(i), b);
                }
            }
        }
    }

    private boolean autoMergeRound() {
        //roots by shared values
        final Map<String, List<Integer>> index = new LinkedHashMap<>();
        for(int i=0; i<parent.length; ++i) {
            if(parent[i] != i) {
                continue;
            }
            final Group group = groups[i];
            for(int f=0; f<group.values.length; ++f) {
                for(final String value : group.values[f]) {
                    if(!value.equals(EMPTY_STRING_KEY)) {
                        index.computeIfAbsent(
                                group.typeIndex + "\u0000" + f + "\u0000" + value,
                                k -> new ArrayList<>()).add(i);
                    }
                }
            }
        }

        //compatible candidates
        final PairResults tested = new PairResults();
        final List<int[]> candidates = new ArrayList<>();
        final Map<Integer, List<Integer>> neighbours = new LinkedHashMap<>();
        final PairTest test = (a, b) -> {
            //only pairs whose own values fit are remembered
            if(!compatible(a, groups[a], b, groups[b])) {
                return;
            }
            final long id = pairId(a, b);
            if(tested.get(id) != null) {
                return;
            }
            final boolean ok = tentative(a, b);
            tested.put(id, ok);
            if(ok) {
                candidates.add(new int[]{Math.min(a, b), Math.max(a, b)});
                neighbours.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
                neighbours.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
            }
        };
        for(final List<Integer> bucket : index.values()) {
            pairs(bucket, test);
        }
        if(candidates.isEmpty()) {
            return false;
        }

        //ambiguous: compatible with candidates that conflict with each other.
        //Groups with the same neighbours, themselves included, get the same
        //answer: e.g. a hundred mentions of a village fit each other
        final Set<Integer> ambiguous = new HashSet<>();
        final Map<List<Integer>, Boolean> answers = new HashMap<>();
        for(final Map.Entry<Integer, List<Integer>> entry : neighbours.entrySet()) {
            final List<Integer> list = entry.getValue();
            final List<Integer> closed = new ArrayList<>(list);
            closed.add(entry.getKey());
            Collections.sort(closed);
            Boolean conflicting = answers.get(closed);
            if(conflicting == null) {
                conflicting = false;
                search:
                for(int i=0; i<list.size(); ++i) {
                    for(int j=i+1; j<list.size(); ++j) {
                        final int x = list.get(i), y = list.get(j);
                        final long id = pairId(x, y);
                        Boolean ok = tested.get(id);
                        if(ok == null) {
                            ok = compatible(x, groups[x], y, groups[y]) && tentative(x, y);
                            tested.put(id, ok);
                        }
                        if(!ok) {
                            conflicting = true;
                            break search;
                        }
                    }
                }
                answers.put(closed, conflicting);
            }
            if(conflicting) {
                ambiguous.add(entry.getKey());
            }
        }

        //merge the unambiguous ones, deterministically
        Collections.sort(candidates, (p, q) -> p[0]!=q[0]
                ? Integer.compare(p[0], q[0])
                : Integer.compare(p[1], q[1]));
        boolean merged = false;
        for(final int[] pair : candidates) {
            if(!ambiguous.contains(pair[0]) && !ambiguous.contains(pair[1])
                    && find(pair[0])!=find(pair[1])) {
                merged |= commit(pair[0], pair[1], false);
            }
        }
        return merged;
    }



    private KnowledgeGraph build() {
        final Map<Integer, List<Integer>> byRoot = new LinkedHashMap<>();
        for(int i=0; i<parent.length; ++i) {
            byRoot.computeIfAbsent(find(i), k -> new ArrayList<>()).add(i);
        }

        final Map<Integer, Entity> entities = new LinkedHashMap<>();
        final Map<Integer, int[]> entityAttributes = new HashMap<>();
        for(final Map.Entry<Integer, List<Integer>> entry : byRoot.entrySet()) {
            final String typeName = typeNames.get(groups[entry.getKey()].typeIndex);
            final List<String> typeAttributes = attributes.get(groups[entry.getKey()].typeIndex);
            final Type objectType = schema.getObjectType(typeName);
            final List<Member> members = new ArrayList<>();
            for(final int node : entry.getValue()) {
                members.add(nodes.get(node));
            }

            //the object type's attributes and those of the members
            final int[] index = new int[typeAttributes.size()];
            final List<String> names = new ArrayList<>();
            final List<List<StatedValue>> values = new ArrayList<>();
            for(int f=0; f<typeAttributes.size(); ++f) {
                final String attribute = typeAttributes.get(f);
                boolean shown = objectType!=null && objectType.getAttribute(attribute)!=null;
                final Map<String, StatedValue> distinctValues = new LinkedHashMap<>();
                for(final int node : entry.getValue()) {
                    final Member member = nodes.get(node);
                    final Object value = member.getInstance().get(attribute);
                    shown |= value != null;
                    if(value!=null && !(value instanceof Reference)) {
                        distinctValues.computeIfAbsent(normalize(value),
                                k -> new StatedValue(value))
                                .addEvidence(member.getEvidence());
                    }
                }
                index[f] = shown ? names.size() : -1;
                if(shown) {
                    names.add(attribute);
                    values.add(new ArrayList<>(distinctValues.values()));
                }
            }
            entities.put(entry.getKey(), new Entity(typeName, names, members, values));
            entityAttributes.put(entry.getKey(), index);
        }

        //normally one target per attribute, all members' targets were unified
        for(final Map.Entry<Integer, List<Integer>> entry : byRoot.entrySet()) {
            final Entity entity = entities.get(entry.getKey());
            final int[] index = entityAttributes.get(entry.getKey());
            for(final int node : entry.getValue()) {
                final int[] references = nodeReferences[node];
                for(int f=0; f<references.length; ++f) {
                    if(references[f] >= 0) { //the member has it, so it's shown
                        entity.addReference(index[f], entities.get(find(references[f])),
                                nodes.get(node).getEvidence());
                    }
                }
            }
        }

        return new KnowledgeGraph(new ArrayList<>(entities.values()),
                nodes.size(), evidenceCount);
    }
}
