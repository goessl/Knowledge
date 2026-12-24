package genealogy;

import genealogy.person.Person;
import java.time.LocalDate;



public class TestPerson {
    public static void main(String[] args) {
        final Person person = new Person(
                "Max", null,
                LocalDate.of(2000, 1, 1), null,
                "Musterstadt", null,
                null
        );
        System.out.println(person);
    }
}
