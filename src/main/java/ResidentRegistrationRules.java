final class ResidentRegistrationRules {
    static final int MAX_NAME_LENGTH = 100;
    static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MIN_LOGIN_LENGTH = 3;
    private static final int MAX_LOGIN_LENGTH = 30;
    static final String LOGIN_PATTERN = "[a-zA-Z0-9_]{%d,%d}".formatted(MIN_LOGIN_LENGTH, MAX_LOGIN_LENGTH);

    private ResidentRegistrationRules() {
    }

    static void validate(String name, String login, String password) {
        if (name.isBlank() || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Įveskite gyventojo vardą. Jį gali sudaryti iki %d simbolių."
                    .formatted(MAX_NAME_LENGTH));
        }
        if (!login.matches(LOGIN_PATTERN)) {
            throw new IllegalArgumentException("Netinkamas prisijungimo vardas. Įveskite %d–%d simbolių. "
                    .formatted(MIN_LOGIN_LENGTH, MAX_LOGIN_LENGTH)
                    + "Tinka raidės (A–Z, a–z), skaitmenys ir pabraukimo ženklas (_).");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Įveskite bent %d simbolių slaptažodį.".formatted(MIN_PASSWORD_LENGTH));
        }
    }
}
