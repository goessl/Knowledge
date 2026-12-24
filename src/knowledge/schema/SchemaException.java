package knowledge.schema;



/**
 * A syntax or semantic error in a schema text, with its position.
 */
public final class SchemaException extends Exception {

    private final int line, column;



    /**
     * @param message description without position
     * @param line 1 based line
     * @param column 1 based column
     */
    public SchemaException(final String message, final int line, final int column) {
        super("Line " + line + ", column " + column + ": " + message);
        this.line = line;
        this.column = column;
    }



    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }
}
