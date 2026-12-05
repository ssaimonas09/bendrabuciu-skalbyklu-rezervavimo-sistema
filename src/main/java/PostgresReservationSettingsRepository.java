import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class PostgresReservationSettingsRepository implements ReservationSettingsSource {
    private final String url;
    private final String dbUser;
    private final String dbPassword;

    public PostgresReservationSettingsRepository(String url, String dbUser, String dbPassword) {
        this.url = url;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
    }

    @Override
    public ReservationSettings findForDormitory(int dormitoryId) {
        String sql = "SELECT reservation_minutes, opens_at, closes_at "
                + "FROM dormitories WHERE id = ?";
        try (Connection connection = DriverManager.getConnection(url, dbUser, dbPassword);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, dormitoryId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException("Bendrabutis nerastas.");
                }
                return new ReservationSettings(
                        result.getInt("reservation_minutes"),
                        result.getTime("opens_at").toLocalTime(),
                        result.getTime("closes_at").toLocalTime());
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Nepavyko perskaityti bendrabucio nustatymu.", exception);
        }
    }

    public void updateReservationDuration(int dormitoryId, int minutes) {
        if (minutes < ReservationSettings.MIN_DURATION_MINUTES || minutes > ReservationSettings.MAX_DURATION_MINUTES) {
            throw new IllegalArgumentException("Trukmė turi būti nuo %d iki %d min.".formatted(
                    ReservationSettings.MIN_DURATION_MINUTES, ReservationSettings.MAX_DURATION_MINUTES));
        }
        try (Connection connection = DriverManager.getConnection(url, dbUser, dbPassword);
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE dormitories SET reservation_minutes = ? WHERE id = ?")) {
            statement.setInt(1, minutes);
            statement.setInt(2, dormitoryId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Bendrabutis nerastas.");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Nepavyko pakeisti trukmes.", exception);
        }
    }
}
