import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class AccountRepository {

    private final Connection connection;

    public AccountRepository(Connection connection) {
        this.connection = connection;
    }

    public boolean exists(String username) throws SQLException {
        String query = "SELECT id FROM accounts WHERE username = '" + username + "'";
        try (Statement statement = connection.createStatement();
             ResultSet results = statement.executeQuery(query)) {
            return results.next();
        }
    }
}
