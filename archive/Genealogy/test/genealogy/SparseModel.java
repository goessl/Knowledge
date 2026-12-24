package genealogy;

import java.util.AbstractList;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map.Entry;
import javax.swing.AbstractListModel;
import javax.swing.ListModel;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;



public class SparseModel<V> extends AbstractListModel<Entry<Integer, V>> {
    //key: map key
    //index: dense index
    //row: sparse index
    
    private final ListModel<Entry<Integer, V>> list;
    private int size;
    private final ListDataListener listener = new ListDataListener() {
        @Override
        public void intervalAdded(final ListDataEvent e) {
            final int oldSize = size;
            size = getSize();
            if(e.getIndex0() == 0) { //new first keys and the gap after them
                fireIntervalAdded(SparseModel.this, 0, size-oldSize-1);
            } else if(e.getIndex1() == list.getSize()-1) { //new last keys and the gap before them
                fireIntervalAdded(SparseModel.this, oldSize, size-1);
            } else { //filled gaps
                fireContentsChanged(SparseModel.this, rowOf(e.getIndex0()), rowOf(e.getIndex1()));
            }
        }
        
        @Override
        public void intervalRemoved(final ListDataEvent e) {
            final int oldSize = size;
            size = getSize();
            if(e.getIndex0() == 0) { //first keys and the gap after them
                fireIntervalRemoved(SparseModel.this, 0, oldSize-size-1);
            } else if(e.getIndex0() == list.getSize()) { //last keys and the gap before them
                fireIntervalRemoved(SparseModel.this, size, oldSize-1);
            } else { //became gaps between the neighbours
                fireContentsChanged(SparseModel.this, rowOf(e.getIndex0()-1)+1, rowOf(e.getIndex0())-1);
            }
        }
        
        @Override
        public void contentsChanged(final ListDataEvent e) { //keys stay, only values were replaced
            fireContentsChanged(SparseModel.this, rowOf(e.getIndex0()), rowOf(e.getIndex1()));
        }
    };
    
    private int rowOf(final int index) {
        return list.getElementAt(index).getKey() - list.getElementAt(0).getKey();
    }
    
    
    
    public SparseModel(final ListModel<Entry<Integer, V>> list) {
        this.list = list;
        this.list.addListDataListener(listener);
        size = list.getSize();
    }
    
    
    
    private int search(final int key) {
        return Collections.binarySearch(
                new AbstractList<Entry<Integer, V>>() {
                    @Override
                    public Entry<Integer, V> get(final int index) {
                        return list.getElementAt(index);
                    }
                    
                    @Override
                    public int size() {
                        return list.getSize();
                    }
                },
                new SimpleImmutableEntry<>(key, null),
                Comparator.comparing(Entry::getKey, Integer::compare)
        );
    }
    
    
    
    @Override
    public int getSize() {
        if(list.getSize() > 0) {
            final int first = list.getElementAt(0).getKey();
            final int last = list.getElementAt(list.getSize()-1).getKey();
            //return last - first + 1
            return Math.addExact(Math.subtractExact(last, first), 1);
        } else {
            return 0;
        }
    }
    
    @Override
    public Entry<Integer, V> getElementAt(final int row) {
        final int index = search(list.getElementAt(0).getKey() + row);
        if(index >= 0) {
            return list.getElementAt(index);
        } else {
            return null;
        }
    }
}
