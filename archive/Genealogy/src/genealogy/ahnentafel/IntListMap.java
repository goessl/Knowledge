package genealogy.ahnentafel;

import betterswing.collections.lists.ArrayListModel;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import javax.swing.ListModel;
import javax.swing.event.ListDataListener;



public class IntListMap<V> extends AbstractMap<Integer, V>
        implements ListModel<Entry<Integer, V>> {
    
    private final ArrayListModel<Entry<Integer, V>> list
            = new ArrayListModel<>();
    
    
    
    public int search(final int key) {
        return Collections.binarySearch(
                list,
                new SimpleImmutableEntry<>(key, null),
                Comparator.comparing(Entry::getKey, Integer::compare)
        );
    }
    
    //AbstractMap<Integer, Person>
    //necessary for a modifiable Map<Integer, Person>
    @Override
    public V put(final Integer key, final V value) {
        Objects.requireNonNull(key);
        
        final int index = search(key);
        final Entry<Integer, V> entry = new SimpleImmutableEntry<>(key, value);
        if(index < 0) { //key not contained
            list.add(-(index+1), entry);
            return null;
        } else { //key contained
            return list.set(index, entry).getValue();
        }
    }
    
    @Override
    public Set<Entry<Integer, V>> entrySet() {
        return new AbstractSet<Entry<Integer, V>>() {
            @Override
            public Iterator<Entry<Integer, V>> iterator() {
                return list.iterator();
            }
            
            @Override
            public int size() {
                return list.size();
            }
        };
    }
    
    /*
    //using binary search instead of linear iterator for performance
    @Override
    public V remove(final Object key) {
        if(!(key instanceof Integer)) {
            return null;
        }
        final int index = search((int)key);
        return index>=0 ? list.remove(index).getValue() : null;
    }
    
    @Override
    public V get(final Object key) {
        if(!(key instanceof Integer)) {
            return null;
        }
        final int index = search((int)key);
        return index>=0 ? list.get(index).getValue() : null;
    }
    
    @Override
    public boolean containsKey(final Object key) {
        if(!(key instanceof Integer)) {
            return false;
        }
        return search((int)key) >= 0;
    }
    
    //bulk operations for performance
    @Override
    public void clear() {
        list.clear();
    }
    */
    
    
    
    
    //ListModel
    @Override
    public int getSize() {
        return list.getSize();
    }
    
    @Override
    public Entry<Integer, V> getElementAt(final int index) {
        return list.getElementAt(index);
    }
    
    @Override
    public void addListDataListener(final ListDataListener listener) {
        list.addListDataListener(listener);
    }
    
    @Override
    public void removeListDataListener(final ListDataListener listener) {
        list.removeListDataListener(listener);
    }
}
