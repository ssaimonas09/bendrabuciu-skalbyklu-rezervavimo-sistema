public final class Account {
    static final int MAX_NAME_LENGTH = 100;
    static final int MIN_PASSWORD_LENGTH = 8;
    static final int MIN_LOGIN_LENGTH = 3;
    static final int MAX_LOGIN_LENGTH = 30;
    static final String LOGIN_PATTERN = "[a-zA-Z0-9_]{%d,%d}".formatted(MIN_LOGIN_LENGTH, MAX_LOGIN_LENGTH);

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
