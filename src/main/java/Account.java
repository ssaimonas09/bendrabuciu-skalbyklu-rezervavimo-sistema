public final class Account {
    private final User user;
    private final String role;

    public Account(User user, String role) {
        this.user = user;
        this.role = role;
    }

    public User getUser() {
        return user;
    }

    public boolean isAdmin() {
        return role.equals("ADMIN");
    }
}
