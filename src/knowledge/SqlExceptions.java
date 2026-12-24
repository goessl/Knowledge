package knowledge;

import java.sql.SQLException;



/**
 * Formats {@link SQLException}s the way the JDBC tutorial reports them:
 * every chained exception and cause, each with SQLState, vendor error code
 * and message.
 */
public final class SqlExceptions {

    private SqlExceptions() {
    }



    /**
     * @param ex the exception
     * @return one line per exception in the chain
     */
    public static String describe(final SQLException ex) {
        final StringBuilder text = new StringBuilder();
        //SQLException iterates its getNextException() chain and each one's causes
        for(final Throwable t : ex) {
            if(text.length() > 0) {
                text.append(System.lineSeparator());
            }
            if(t instanceof SQLException) {
                final SQLException sql = (SQLException)t;
                text.append(sql.getMessage())
                    .append(" (SQLState ").append(sql.getSQLState())
                    .append(", error code ").append(sql.getErrorCode()).append(')');
            } else {
                text.append("Cause: ").append(t);
            }
        }
        return text.toString();
    }
}
