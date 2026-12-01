import java.util.HashMap;
import java.util.Map;

public class UserDirectory {

    private final Map<String, String> emailsByUsername = new HashMap<>();

    public void register(String username, String email) {
        emailsByUsername.put(username, email);
    }

    public String emailDomain(String username) {
        String email = emailsByUsername.get(username);
        if (email == null) {
            throw new IllegalArgumentException("Unknown user: " + username);
        }
        return email.substring(email.indexOf('@') + 1);
    }
}
