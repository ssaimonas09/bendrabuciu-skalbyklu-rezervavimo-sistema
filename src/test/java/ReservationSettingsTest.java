import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ReservationSettingsTest {
    private static final int DORMITORY_A_ID = 1;
    private static final int DORMITORY_B_ID = 2;
    private static final int STUDENT_ID = 101;
    private static final int MACHINE_ID = 2;

    @Test
    void calculatesEndTimeUsingEachDormitoryDuration() {
        Clock clock = Clock.fixed(Instant.parse("2030-11-19T12:00:00Z"), ZoneOffset.UTC);
        LocalTime opensAt = LocalTime.of(7, 0);
        LocalTime closesAt = LocalTime.of(23, 0);
        Map<Integer, ReservationSettings> settingsByDormitory = Map.of(
                DORMITORY_A_ID, new ReservationSettings(90, opensAt, closesAt),
                DORMITORY_B_ID, new ReservationSettings(60, opensAt, closesAt));
        ReservationService service = new ReservationService(
                new InMemoryReservationRepository(), clock, dormitoryId -> settingsByDormitory.get(dormitoryId));
        LocalDate date = LocalDate.of(2030, 11, 20);
        LocalDateTime start = date.atTime(15, 0);

        Reservation reservationA = service.createReservation(
                new User(STUDENT_ID, "A", DORMITORY_A_ID), new WashingMachine(MACHINE_ID, DORMITORY_A_ID), start);
        Reservation reservationB = service.createReservation(
                new User(STUDENT_ID, "B", DORMITORY_B_ID), new WashingMachine(MACHINE_ID, DORMITORY_B_ID), start);

        assertEquals(date.atTime(16, 30), reservationA.getEndTime());
        assertEquals(date.atTime(16, 0), reservationB.getEndTime());
    }

    @Test
    void bookingFormOffersOnlyStartsThatFitBeforeClosing() throws IOException {
        ReservationSettings settings = new ReservationSettings(60, LocalTime.of(6, 0), LocalTime.of(8, 15));
        Account resident = new Account(new User(STUDENT_ID, "A", DORMITORY_A_ID), "RESIDENT");
        WashingMachine machine = new WashingMachine(MACHINE_ID, DORMITORY_A_ID);

        String page = new PageRenderer().renderResidentHome(resident, "", List.of(machine), List.of(), settings);

        assertFalse(offersStartTime(page, "05:30"));
        assertTrue(offersStartTime(page, "06:00"));
        assertTrue(offersStartTime(page, "06:30"));
        assertTrue(offersStartTime(page, "07:00"));
        assertFalse(offersStartTime(page, "07:30"));
    }

    private boolean offersStartTime(String page, String time) {
        return page.contains("<option value='" + time + "'");
    }
}
