package genealogy.person;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;



/**
 * Immutable Person data class.
 */
public class Person implements Serializable {
    //all types immutable
    private final String forename, surname;
    private final LocalDate birthdate, deathdate;
    private final String birthplace, deathplace;
    private final String notes;
    
    
    
    public Person() {
        this(null, null, null, null, null, null, null);
    }
    
    public Person(final Person person) throws NullPointerException {
        Objects.requireNonNull(person);
        forename = person.forename;
        surname = person.surname;
        birthdate = person.birthdate;
        deathdate = person.deathdate;
        birthplace = person.birthplace;
        deathplace = person.deathplace;
        notes = person.notes;
    }
    
    public Person(final String forename, final String surname,
            final LocalDate birthdate, final LocalDate deathdate,
            final String birthplace, final String deathplace,
            final String notes) {
        this.forename = forename;
        this.surname = surname;
        this.birthdate = birthdate;
        this.deathdate = deathdate;
        this.birthplace = birthplace;
        this.deathplace = deathplace;
        this.notes = notes;
    }
    
    
    
    public String getForename() { return forename; }
    public String getSurname() { return surname; }
    public LocalDate getBirthdate() { return birthdate; }
    public LocalDate getDeathdate() { return deathdate; }
    public String getBirthplace() { return birthplace; }
    public String getDeathplace() { return deathplace; }
    public String getNotes() { return notes; }
    
    
    
    @Override
    public int hashCode() {
        return Objects.hash(
            forename, surname,
            birthdate, deathdate,
            birthplace, deathplace,
            notes
        );
    }
    
    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj == null) {
            return false;
        }
        if(getClass() != obj.getClass()) {
            return false;
        }
        final Person other = (Person)obj;
        return Objects.equals(forename, other.forename)
            && Objects.equals(surname, other.surname)
            && Objects.equals(birthplace, other.birthplace)
            && Objects.equals(deathplace, other.deathplace)
            && Objects.equals(birthdate, other.birthdate)
            && Objects.equals(deathdate, other.deathdate)
            && Objects.equals(notes, other.notes);
    }
    
    @Override
    public String toString() {
        return "Person{" + "forename=" + forename + ", surname=" + surname + ", birthdate=" + birthdate + ", deathdate=" + deathdate + ", birthplace=" + birthplace + ", deathplace=" + deathplace + ", notes=" + notes + '}';
    }
}
