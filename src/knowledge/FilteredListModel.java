package knowledge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import javax.swing.AbstractListModel;
import javax.swing.ListModel;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;



/**
 * Shows the elements of another list model that pass a filter, in their
 * order. Changes of the source are passed on as precisely as possible, so
 * e.g. a list keeps its selection when an element is replaced.
 */
public class FilteredListModel<E> extends AbstractListModel<E> {

    private final ListModel<E> source;
    private Predicate<? super E> filter = e -> true;
    /** Source indices of the shown elements, ascending. */
    private final List<Integer> shown = new ArrayList<>();



    public FilteredListModel(final ListModel<E> source) throws NullPointerException {
        this.source = Objects.requireNonNull(source);
        source.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(final ListDataEvent e) {
                onAdded(e.getIndex0(), e.getIndex1());
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                onRemoved(e.getIndex0(), e.getIndex1());
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                onChanged(e.getIndex0(), e.getIndex1());
            }
        });
        for(int i=0; i<source.getSize(); ++i) {
            shown.add(i);
        }
    }



    /** Shows the elements passing the filter, all if null. */
    public void setFilter(final Predicate<? super E> filter) {
        this.filter = filter!=null ? filter : e -> true;
        refilter();
    }

    /** Filters anew, e.g. when what the filter depends on changed. */
    public void refilter() {
        final List<Integer> now = new ArrayList<>();
        for(int i=0; i<source.getSize(); ++i) {
            if(filter.test(source.getElementAt(i))) {
                now.add(i);
            }
        }
        if(now.equals(shown)) {
            return;
        }
        final int old = shown.size();
        shown.clear();
        if(old > 0) {
            fireIntervalRemoved(this, 0, old-1);
        }
        shown.addAll(now);
        if(!now.isEmpty()) {
            fireIntervalAdded(this, 0, now.size()-1);
        }
    }

    /** @return index in the source of the element shown at the index */
    public int toSourceIndex(final int index) throws IndexOutOfBoundsException {
        return shown.get(index);
    }

    /** @return where the source's element is shown, -1 if filtered out */
    public int toShownIndex(final int sourceIndex) {
        final int index = Collections.binarySearch(shown, sourceIndex);
        return index>=0 ? index : -1;
    }

    /**
     * @param indices shown indices
     * @return the source indices, in the same order
     */
    public int[] toSourceIndices(final int[] indices) {
        final int[] result = new int[indices.length];
        for(int i=0; i<indices.length; ++i) {
            result[i] = toSourceIndex(indices[i]);
        }
        return result;
    }



    /** @return how many shown elements are before the source index */
    private int position(final int sourceIndex) {
        final int index = Collections.binarySearch(shown, sourceIndex);
        return index>=0 ? index : -index-1;
    }

    private void onAdded(final int index0, final int index1) {
        final int count = index1 - index0 + 1;
        final int position = position(index0);
        for(int i=position; i<shown.size(); ++i) {
            shown.set(i, shown.get(i) + count);
        }
        final List<Integer> added = new ArrayList<>();
        for(int i=index0; i<=index1; ++i) {
            if(filter.test(source.getElementAt(i))) {
                added.add(i);
            }
        }
        shown.addAll(position, added);
        if(!added.isEmpty()) {
            fireIntervalAdded(this, position, position + added.size() - 1);
        }
    }

    private void onRemoved(final int index0, final int index1) {
        final int count = index1 - index0 + 1;
        final int start = position(index0), end = position(index1 + 1);
        shown.subList(start, end).clear();
        for(int i=start; i<shown.size(); ++i) {
            shown.set(i, shown.get(i) - count);
        }
        if(end > start) {
            fireIntervalRemoved(this, start, end - 1);
        }
    }

    private void onChanged(final int index0, final int index1) {
        if(index0 < 0) { //unknown what changed
            refilter();
            if(!shown.isEmpty()) {
                fireContentsChanged(this, 0, shown.size() - 1);
            }
            return;
        }
        final int last = Math.min(index1, source.getSize() - 1);
        final int start = position(index0), end = position(last + 1);
        final List<Integer> now = new ArrayList<>();
        for(int i=index0; i<=last; ++i) {
            if(filter.test(source.getElementAt(i))) {
                now.add(i);
            }
        }
        final List<Integer> range = shown.subList(start, end);
        final int before = range.size(), after = now.size();
        range.clear();
        range.addAll(now);
        final int same = Math.min(before, after);
        if(same > 0) {
            fireContentsChanged(this, start, start + same - 1);
        }
        if(after > before) {
            fireIntervalAdded(this, start + before, start + after - 1);
        } else if(before > after) {
            fireIntervalRemoved(this, start + after, start + before - 1);
        }
    }



    @Override
    public int getSize() {
        return shown.size();
    }

    @Override
    public E getElementAt(final int index) {
        return source.getElementAt(shown.get(index));
    }
}
