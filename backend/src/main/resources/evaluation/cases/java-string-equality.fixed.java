public class AccessPolicy {

    public boolean canDelete(String role) {
        if ("admin".equals(role)) {
            return true;
        }
        return false;
    }
}
