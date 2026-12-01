public class AccessPolicy {

    public boolean canDelete(String role) {
        if (role == "admin") {
            return true;
        }
        return false;
    }
}
