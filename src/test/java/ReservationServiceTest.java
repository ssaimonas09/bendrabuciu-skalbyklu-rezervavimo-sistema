import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ReservationServiceTest {
    private static final int DORMITORY_A_ID = 1;
    private static final int DORMITORY_B_ID = 2;
    private static final int STUDENT_ID = 101;
    private static final int NEIGHBOUR_ID = 102;
    private static final int MACHINE_ID = 2;
    private static final int SECOND_MACHINE_ID = 3;
    private static final LocalDate BOOKING_DATE = LocalDate.of(2030, 11, 20);

    private final User studentA = new User(STUDENT_ID, "Student A", DORMITORY_A_ID);
    private final User neighbourA = new User(NEIGHBOUR_ID, "Neighbour A", DORMITORY_A_ID);
    private final User studentB = new User(STUDENT_ID, "Student B", DORMITORY_B_ID);
    private final WashingMachine machineA = new WashingMachine(MACHINE_ID, DORMITORY_A_ID);
    private final WashingMachine secondMachineA = new WashingMachine(SECOND_MACHINE_ID, DORMITORY_A_ID);
    private final WashingMachine machineB = new WashingMachine(MACHINE_ID, DORMITORY_B_ID);
    private final LocalDateTime start = BOOKING_DATE.atTime(15, 0);

    private final InMemoryReservationRepository repository = new InMemoryReservationRepository();
    private final Clock clock = Clock.fixed(Instant.parse("2030-11-19T12:00:00Z"), ZoneOffset.UTC);
    private final ReservationSettings settings = new ReservationSettings(
            60, LocalTime.of(7, 0), LocalTime.of(23, 0));
    private final ReservationService service = new ReservationService(repository, clock, id -> settings);

    @Test
    void createsReservationInOwnDormitory() {
        Reservation reservation = service.createReservation(studentA, machineA, start);

        List<Reservation> stored = repository.findByDormitoryId(DORMITORY_A_ID);
        assertOnlyReservation(stored, reservation);
        Reservation saved = stored.getFirst();
        assertEquals(studentA.getId(), saved.getUserId());
        assertEquals(machineA.getId(), saved.getWashingMachineId());
        assertEquals(DORMITORY_A_ID, saved.getDormitoryId());
        assertEquals(start, saved.getStartTime());
        assertEquals(BOOKING_DATE.atTime(16, 0), saved.getEndTime());
    }

    @Test
    void rejectsMachineFromOtherDormitory() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(studentA, machineB, start));

        assertEquals("Negalima rezervuoti kito bendrabučio mašinos.", error.getMessage());
        assertTrue(repository.findByDormitoryId(DORMITORY_A_ID).isEmpty());
        assertTrue(repository.findByDormitoryId(DORMITORY_B_ID).isEmpty());
    }

    @Test
    void rejectsMachineOverlapWhenNewBookingStartsLater() {
        Reservation first = service.createReservation(studentA, machineA, start);

        assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(neighbourA, machineA, start.plusMinutes(30)));
        assertOnlyReservation(repository.findByDormitoryId(DORMITORY_A_ID), first);
    }

    @Test
    void rejectsMachineOverlapWhenNewBookingStartsEarlier() {
        Reservation first = service.createReservation(studentA, machineA, start);

        assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(neighbourA, machineA, start.minusMinutes(30)));
        assertOnlyReservation(repository.findByDormitoryId(DORMITORY_A_ID), first);
    }

    @Test
    void allowsAdjacentReservationsForSameMachine() {
        service.createReservation(studentA, machineA, start);
        Reservation second = service.createReservation(neighbourA, machineA, start.plusHours(1));

        assertEquals(2, repository.findByDormitoryId(DORMITORY_A_ID).size());
        assertEquals(BOOKING_DATE.atTime(17, 0), second.getEndTime());
    }

    @Test
    void rejectsOverlappingReservationsForSameUser() {
        Reservation first = service.createReservation(studentA, machineA, start);

        assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(studentA, secondMachineA, start.plusMinutes(30)));
        assertOnlyReservation(repository.findByDormitoryId(DORMITORY_A_ID), first);
    }

    @Test
    void allowsAdjacentReservationsForSameUser() {
        service.createReservation(studentA, machineA, start);
        service.createReservation(studentA, secondMachineA, start.plusHours(1));

        assertEquals(2, repository.findByDormitoryId(DORMITORY_A_ID).size());
    }

    @Test
    void rejectsReservationBeforeOpeningTime() {
        assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(studentA, machineA, BOOKING_DATE.atTime(6, 30)));
        assertTrue(repository.findByDormitoryId(DORMITORY_A_ID).isEmpty());
    }

    @Test
    void allowsReservationStartingAtOpeningTime() {
        Reservation reservation = service.createReservation(studentA, machineA, BOOKING_DATE.atTime(7, 0));

        assertEquals(BOOKING_DATE.atTime(7, 0), reservation.getStartTime());
        assertEquals(BOOKING_DATE.atTime(8, 0), reservation.getEndTime());
    }

    @Test
    void allowsReservationEndingAtClosingTime() {
        Reservation reservation = service.createReservation(studentA, machineA, BOOKING_DATE.atTime(22, 0));

        assertOnlyReservation(repository.findByDormitoryId(DORMITORY_A_ID), reservation);
        assertEquals(BOOKING_DATE.atTime(23, 0), reservation.getEndTime());
    }

    @Test
    void rejectsReservationEndingAfterClosingTime() {
        assertThrows(IllegalArgumentException.class, () ->
                service.createReservation(studentA, machineA, BOOKING_DATE.atTime(22, 30)));
        assertTrue(repository.findByDormitoryId(DORMITORY_A_ID).isEmpty());
    }

    @Test
    void rejectsPastReservation() {
        LocalDateTime oneHourAgo = LocalDateTime.now(clock).minusHours(1);

        assertThrows(IllegalArgumentException.class, () -> service.createReservation(studentA, machineA, oneHourAgo));
        assertTrue(repository.findByDormitoryId(DORMITORY_A_ID).isEmpty());
    }

    @Test
    void rejectsReservationAtCurrentTime() {
        LocalDateTime now = LocalDateTime.now(clock);

        assertThrows(IllegalArgumentException.class, () -> service.createReservation(studentA, machineA, now));
        assertTrue(repository.findByDormitoryId(DORMITORY_A_ID).isEmpty());
    }

    @Test
    void cannotSeeOtherDormitoryReservationsWithSameUserId() {
        Reservation reservationA = service.createReservation(studentA, machineA, start);
        Reservation reservationB = service.createReservation(studentB, machineB, start);

        assertOnlyReservation(service.getUpcomingReservationsForUser(studentA), reservationA);
        assertOnlyReservation(service.getUpcomingReservationsForUser(studentB), reservationB);
    }

    @Test
    void cannotCancelOtherDormitoryReservation() {
        Reservation reservationB = service.createReservation(studentB, machineB, start);

        assertThrows(IllegalArgumentException.class, () -> service.cancelReservation(studentA, reservationB.getId()));
        assertOnlyReservation(service.getUpcomingReservationsForUser(studentB), reservationB);
    }

    @Test
    void cannotSeeOtherStudentsReservationsInSameDormitory() {
        service.createReservation(neighbourA, machineA, start);
        Reservation own = service.createReservation(studentA, secondMachineA, start);

        assertOnlyReservation(service.getUpcomingReservationsForUser(studentA), own);
    }

    @Test
    void cannotCancelOtherStudentsReservationInSameDormitory() {
        Reservation neighboursBooking = service.createReservation(neighbourA, machineA, start);

        assertThrows(IllegalArgumentException.class, () ->
                service.cancelReservation(studentA, neighboursBooking.getId()));
        assertOnlyReservation(service.getUpcomingReservationsForUser(neighbourA), neighboursBooking);
    }

    @Test
    void ownerCanCancelOwnReservation() {
        Reservation own = service.createReservation(studentA, machineA, start);
        Reservation neighboursBooking = service.createReservation(neighbourA, machineA, start.plusHours(1));

        service.cancelReservation(studentA, own.getId());

        assertTrue(service.getUpcomingReservationsForUser(studentA).isEmpty());
        assertOnlyReservation(repository.findByDormitoryId(DORMITORY_A_ID), neighboursBooking);
    }

    @Test
    void canRebookSameMachineAndTimeAfterCancellation() {
        Reservation cancelled = service.createReservation(studentA, machineA, start);
        service.cancelReservation(studentA, cancelled.getId());

        Reservation replacement = service.createReservation(studentA, machineA, start);

        List<Reservation> upcoming = service.getUpcomingReservationsForUser(studentA);
        assertOnlyReservation(upcoming, replacement);
        assertNotEquals(cancelled.getId(), replacement.getId());
        assertEquals(machineA.getId(), upcoming.getFirst().getWashingMachineId());
        assertEquals(start, upcoming.getFirst().getStartTime());
    }

    private static void assertOnlyReservation(List<Reservation> reservations, Reservation expected) {
        assertEquals(1, reservations.size());
        assertEquals(expected.getId(), reservations.getFirst().getId());
    }
}
