package genealogy.ahnentafel;

import betterswing.collections.tables.Column;
import database.LazyMapping;
import database.LazyTable;
import database.TableMapping;
import database.ValueTable;
import genealogy.matricula.Matricula;
import genealogy.person.Person;
import genealogy.person.PersonWithPages;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.function.Function;
import javax.swing.ListModel;
import javax.swing.event.ListDataListener;



/**
 * Ahnentafel stored in a HSQLDB database.
 * <p>
 * Persons and the urls of their documents are cached, the contents of the
 * documents are only loaded by {@link #get}. The list model contains the
 * persons, sorted by key. The connection is not closed by this class.
 */
public class Ahnentafel implements ListModel<Entry<Integer, Person>> {

    public static final int SMALLEST_KEY = 0;
    public static final int LARGEST_KEY = Integer.MAX_VALUE - 1;

    public static int requireKey(final Integer key)
            throws NullPointerException, IndexOutOfBoundsException {
        Objects.requireNonNull(key);
        if(key<SMALLEST_KEY || LARGEST_KEY<key) {
            throw new IndexOutOfBoundsException("Key must be " + SMALLEST_KEY + "<=key<=" + LARGEST_KEY + '!');
        }
        return key;
    }



    /**
     * The documents of a person. The order defines the ids in the database
     * (person 0: 0-5, person 1: 6-11, ...), so never reorder, insert or add!
     */
    private static enum Document {
        TAUFINDEX("Taufindex", PersonWithPages::getTaufindex),
        TAUFBUCH("Taufbuch", PersonWithPages::getTaufbuch),
        TRAUUNGSINDEX("Trauungsindex", PersonWithPages::getTrauungsindex),
        TRAUUNGSBUCH("Trauungsbuch", PersonWithPages::getTrauungsbuch),
        STERBEINDEX("Sterbeindex", PersonWithPages::getSterbeindex),
        STERBEBUCH("Sterbebuch", PersonWithPages::getSterbebuch);

        private final String name;
        private final Function<PersonWithPages, Matricula> getter;

        private Document(final String name, final Function<PersonWithPages, Matricula> getter) {
            this.name = name;
            this.getter = getter;
        }

        //long, because 6*LARGEST_KEY doesn't fit into an int
        private long id(final int key) {
            return (long)values().length*key + ordinal();
        }
    }



    private final ValueTable<Integer, Person> persons;
    private final LazyTable<Long, String, Matricula> documents; //only urls cached
    private final List<Column<Entry<Integer, Person>, ?>> columns;



    /**
     * Creates the tables if they don't exist yet and loads them.
     */
    public Ahnentafel(final Connection connection)
            throws NullPointerException, SQLException {
        persons = new ValueTable<>(connection, new PersonMapping());
        documents = new LazyTable<>(connection, new DocumentMapping());
        columns = createColumns();
    }

    private List<Column<Entry<Integer, Person>, ?>> createColumns() {
        final List<Column<Entry<Integer, Person>, ?>> list = new ArrayList<>();
        list.add(new Column<>("Key", Integer.class, Entry::getKey));
        list.add(column("Forename", String.class, Person::getForename));
        list.add(column("Surname", String.class, Person::getSurname));
        list.add(column("Birthdate", LocalDate.class, Person::getBirthdate));
        list.add(column("Deathdate", LocalDate.class, Person::getDeathdate));
        list.add(column("Birthplace", String.class, Person::getBirthplace));
        list.add(column("Deathplace", String.class, Person::getDeathplace));
        list.add(column("Notes", String.class, Person::getNotes));
        for(final Document document : Document.values()) {
            list.add(new Column<>(document.name, String.class, (final Entry<Integer, Person> entry) -> {
                return documents.read(document.id(entry.getKey()));
            }));
        }
        return Collections.unmodifiableList(list);
    }

    private static <V> Column<Entry<Integer, Person>, V> column(
            final String name, final Class<V> type, final Function<Person, V> getter) {
        return new Column<>(name, type, (final Entry<Integer, Person> entry) -> {
            return getter.apply(entry.getValue());
        });
    }



    /**
     * Columns for a table of this list model: key, all fields of the person
     * and the urls of the documents, null if not set.
     */
    public List<Column<Entry<Integer, Person>, ?>> getColumns() {
        return columns;
    }

    public boolean containsKey(final int key) {
        return persons.containsKey(key);
    }

    /**
     * Loads a person with all documents.
     *
     * @return null if there is no such person
     */
    public PersonWithPages get(final int key) throws SQLException {
        final Person person = persons.read(key);
        if(person == null) {
            return null;
        }
        return new PersonWithPages(
                person,
                documents.getFull(Document.TAUFINDEX.id(key)),
                documents.getFull(Document.TAUFBUCH.id(key)),
                documents.getFull(Document.TRAUUNGSINDEX.id(key)),
                documents.getFull(Document.TRAUUNGSBUCH.id(key)),
                documents.getFull(Document.STERBEINDEX.id(key)),
                documents.getFull(Document.STERBEBUCH.id(key))
        );
    }

    /**
     * Inserts or replaces a person with all documents.
     */
    public void put(final int key, final PersonWithPages value)
            throws NullPointerException, IndexOutOfBoundsException, SQLException {
        requireKey(key);
        Objects.requireNonNull(value);
        inTransaction(() -> {
            for(final Document document : Document.values()) {
                final long id = document.id(key);
                final Matricula matricula = document.getter.apply(value);
                if(matricula == null) {
                    documents.delete(id);
                    continue;
                }
                final Matricula old = documents.getFull(id);
                if(old == null) {
                    //not putFull, its failing UPDATE would already write the BLOB once
                    documents.createFull(id, matricula);
                } else if(!matricula.equals(old)) { //don't rewrite unchanged scans
                    documents.putFull(id, matricula);
                }
            }
            //last, its change event also repaints the urls
            //copied to a plain Person, else the contents would be cached too
            persons.put(key, new Person(value));
            return null;
        });
    }

    /**
     * Removes a person with all documents. Does nothing if there is no such person.
     */
    public void remove(final int key) throws SQLException {
        inTransaction(() -> {
            for(final Document document : Document.values()) {
                documents.delete(document.id(key));
            }
            persons.delete(key);
            return null;
        });
    }

    /**
     * Discards the caches and loads them again.
     */
    public void reload() throws SQLException {
        documents.reload();
        persons.reload();
    }

    //both tables share the connection, so this includes the work on the documents
    private void inTransaction(final ValueTable.SqlWork<?> work) throws SQLException {
        try {
            persons.inTransaction(work);
        } catch(final SQLException | RuntimeException ex) {
            //the database got rolled back, but the caches didn't
            try {
                reload();
            } catch(final SQLException reloadEx) {
                ex.addSuppressed(reloadEx);
            }
            throw ex;
        }
    }



    //ListModel<Entry<Integer, Person>>
    @Override
    public int getSize() {
        return persons.getSize();
    }

    @Override
    public Entry<Integer, Person> getElementAt(final int index) {
        return persons.getElementAt(index);
    }

    @Override
    public void addListDataListener(final ListDataListener listener) {
        persons.addListDataListener(listener);
    }

    @Override
    public void removeListDataListener(final ListDataListener listener) {
        persons.removeListDataListener(listener);
    }



    private static class PersonMapping implements TableMapping<Integer, Person> {
        @Override
        public String table() {
            return "persons";
        }

        @Override
        public String idColumn() {
            return "id";
        }

        @Override
        public List<String> valueColumns() {
            return Arrays.asList(
                    "forename", "surname",
                    "birthdate", "deathdate",
                    "birthplace", "deathplace",
                    "notes"
            );
        }

        @Override
        public String createTableIfNotExists() {
            return "CREATE TABLE IF NOT EXISTS persons (\n"
                 + "    id INTEGER PRIMARY KEY,\n"
                 + "    forename VARCHAR(255),\n"
                 + "    surname VARCHAR(255),\n"
                 + "    birthdate DATE,\n"
                 + "    deathdate DATE,\n"
                 + "    birthplace VARCHAR(255),\n"
                 + "    deathplace VARCHAR(255),\n"
                 + "    notes LONGVARCHAR\n"
                 + ")";
        }

        @Override
        public Integer readId(final ResultSet rs) throws SQLException {
            return rs.getInt("id");
        }

        @Override
        public Person readValue(final ResultSet rs) throws SQLException {
            return new Person(
                    rs.getString("forename"), rs.getString("surname"),
                    toLocalDate(rs.getDate("birthdate")),
                    toLocalDate(rs.getDate("deathdate")),
                    rs.getString("birthplace"), rs.getString("deathplace"),
                    rs.getString("notes")
            );
        }

        @Override
        public void bindValue(final PreparedStatement ps, final int firstIndex, final Person value) throws SQLException {
            ps.setString(firstIndex, value.getForename());
            ps.setString(firstIndex+1, value.getSurname());
            ps.setDate(firstIndex+2, toSqlDate(value.getBirthdate()));
            ps.setDate(firstIndex+3, toSqlDate(value.getDeathdate()));
            ps.setString(firstIndex+4, value.getBirthplace());
            ps.setString(firstIndex+5, value.getDeathplace());
            ps.setString(firstIndex+6, value.getNotes());
        }
        
        //not set/getObject with LocalDate: HSQLDB 2.7.4 shifts dates before 1582-10-15
        private static Date toSqlDate(final LocalDate date) {
            return date!=null ? Date.valueOf(date) : null;
        }
        
        private static LocalDate toLocalDate(final Date date) {
            return date!=null ? date.toLocalDate() : null;
        }
    }



    private static class DocumentMapping implements LazyMapping<Long, String, Matricula> {
        @Override
        public String table() {
            return "documents";
        }

        @Override
        public String idColumn() {
            return "id";
        }

        @Override
        public List<String> valueColumns() {
            return Collections.singletonList("url");
        }

        @Override
        public List<String> lazyColumns() {
            return Arrays.asList("filename", "content");
        }

        @Override
        public String createTableIfNotExists() {
            //BLOBs live in their own .lobs file, not in memory like the other columns
            return "CREATE TABLE IF NOT EXISTS documents (\n"
                 + "    id BIGINT PRIMARY KEY,\n"
                 + "    filename VARCHAR(255) NOT NULL,\n"
                 + "    url VARCHAR(2048) NOT NULL,\n"
                 + "    content BLOB NOT NULL\n"
                 + ")";
        }

        @Override
        public Long readId(final ResultSet rs) throws SQLException {
            return rs.getLong("id");
        }

        @Override
        public String readValue(final ResultSet rs) throws SQLException {
            return rs.getString("url");
        }

        @Override
        public void bindValue(final PreparedStatement ps, final int firstIndex, final String value) throws SQLException {
            ps.setString(firstIndex, value);
        }

        @Override
        public String summarize(final Matricula full) {
            return full.getUrl();
        }

        @Override
        public Matricula readFull(final ResultSet rs) throws SQLException {
            return new Matricula(
                    rs.getString("url"),
                    rs.getString("filename"),
                    rs.getBytes("content")
            );
        }

        @Override
        public void bindFull(final PreparedStatement ps, final int firstIndex, final Matricula full) throws SQLException {
            bindValue(ps, firstIndex, full.getUrl());
            ps.setString(firstIndex+1, full.getFilename());
            ps.setBytes(firstIndex+2, full.getData());
        }
    }
}
