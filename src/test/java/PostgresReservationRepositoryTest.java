import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PostgresReservationRepositoryTest {
    private static final int DORMITORY_A_ID = 1;
    private static final int DORMITORY_B_ID = 2;
    private static final int STUDENT_ID = 101;
    private static final int MACHINE_ID = 2;

    private PostgresReservationRepository writer;
    private PostgresReservationRepository reader;
    private Reservation reservation;

    @BeforeEach
    void saveTestReservation() {
        String url = System.getenv("JDBC_URL");
        assumeTrue(url != null && !url.isBlank(), "PostgreSQL reikalingas tik integraciniam testui");

        String dbUser = System.getenv("DB_USER");
        String dbPassword = System.getenv("DB_PASSWORD");
        writer = new PostgresReservationRepository(url, dbUser, dbPassword);
        reader = new PostgresReservationRepository(url, dbUser, dbPassword);
        LocalDateTime start = LocalDateTime.of(2099, 1, 1, 15, 0);
        reservation = new Reservation(
                writer.generateId(), DORMITORY_A_ID, STUDENT_ID, MACHINE_ID,
                start, start.plusHours(1));
        writer.save(reservation);
    }

    @AfterEach
    void cleanUpTestReservation() {
        if (reservation != null) writer.delete(reservation);
    }

    @Test
    void readsSavedReservationWithOriginalValues() {
        Reservation readBack = findReservation(DORMITORY_A_ID, reservation.getId());
        assertNotNull(readBack);
        assertEquals(DORMITORY_A_ID, readBack.getDormitoryId());
        assertEquals(STUDENT_ID, readBack.getUserId());
        assertEquals(MACHINE_ID, readBack.getWashingMachineId());
        assertEquals(reservation.getStartTime(), readBack.getStartTime());
        assertEquals(reservation.getEndTime(), readBack.getEndTime());
    }

    @Test
    void excludesReservationFromOtherDormitory() {
        assertNotNull(findReservation(DORMITORY_A_ID, reservation.getId()));
        assertNull(findReservation(DORMITORY_B_ID, reservation.getId()));
    }

    @Test
    void deletesOnlyTheSelectedReservation() {
        LocalDateTime nextStart = reservation.getEndTime();
        Reservation other = new Reservation(writer.generateId(), DORMITORY_A_ID, STUDENT_ID,
                MACHINE_ID, nextStart, nextStart.plusHours(1));
        try {
            writer.save(other);
            assertNotNull(findReservation(DORMITORY_A_ID, reservation.getId()));

            writer.delete(reservation);

            assertNull(findReservation(DORMITORY_A_ID, reservation.getId()));
            assertNotNull(findReservation(DORMITORY_A_ID, other.getId()));
        } finally {
            writer.delete(other);
        }
    }

    private Reservation findReservation(int dormitoryId, int reservationId) {
        for (Reservation found : reader.findByDormitoryId(dormitoryId)) {
            if (found.getId() == reservationId) {
                return found;
            }
        }
        return null;
    }
}
