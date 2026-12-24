package genealogy;

import genealogy.ahnentafel.Ahnentafel;
import genealogy.person.Person;
import java.time.LocalDate;
import java.util.Map.Entry;

public class TestAhnentafel {
    public static void main(String[] args) {
        final Ahnentafel ahnentafel = new Ahnentafel();
        ahnentafel.put(0, new Person(
                "Max", "Mustermann",
                LocalDate.of(2000, 1, 1), null,
                "Musterstadt", null,
                null
        ));
        
        for(final Entry<Integer, Person> entry : ahnentafel.entrySet()) {
            entry.setValue(new Person());
        }
        
        System.out.println(ahnentafel);
    }
}
