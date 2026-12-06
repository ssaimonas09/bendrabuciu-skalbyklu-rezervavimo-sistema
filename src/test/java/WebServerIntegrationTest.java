import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class WebServerIntegrationTest {
    private static final int DORMITORY_A_ID = 1;
    private static final int DORMITORY_B_ID = 2;
    private static final int STUDENT_ID = 101;
    private static final int MACHINE_ID = 2;
    private static final String STUDENT_CREDENTIALS = "student_1_101:student_demo";
    private static final String ADMIN_CREDENTIALS = "admin_1:admin_demo";

    private final String url = System.getenv("JDBC_URL");
    private final String dbUser = System.getenv("DB_USER");
    private final String dbPassword = System.getenv("DB_PASSWORD");
    private final PostgresReservationRepository repository =
            new PostgresReservationRepository(url, dbUser, dbPassword);
    private final PostgresReservationSettingsRepository settings =
            new PostgresReservationSettingsRepository(url, dbUser, dbPassword);
    private final ReservationService service =
            new ReservationService(repository, Clock.systemDefaultZone(), settings);
    private final User studentA = new User(STUDENT_ID, "A", DORMITORY_A_ID);
    private final WashingMachine machineA = new WashingMachine(MACHINE_ID, DORMITORY_A_ID);
    private final User studentB = new User(STUDENT_ID, "B", DORMITORY_B_ID);
    private final WashingMachine machineB = new WashingMachine(MACHINE_ID, DORMITORY_B_ID);
    private final LocalDate bookingDate = LocalDate.now().plusYears(1);
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private String base;

    @BeforeEach
    void startServer() throws Exception {
        assumeTrue(url != null && !url.isBlank(), "Reikalingas PostgreSQL");
        server = new WebServer(url, dbUser, dbPassword).start(0);
        base = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void rejectsMissingOrInvalidApiCredentials() throws Exception {
        assertEquals(401, getApiResponse("/api/reservations", null).statusCode());
        assertEquals(401, getApiResponse("/api/reservations", "student_1_101:wrong").statusCode());
    }

    @Test
    void residentCanQueryReservationsOnlyInOwnDormitory() throws Exception {
        String reservationsPath = "/api/reservations?dormitoryId=";
        assertEquals(200, getApiResponse(reservationsPath + DORMITORY_A_ID, STUDENT_CREDENTIALS).statusCode());
        assertEquals(403, getApiResponse(reservationsPath + DORMITORY_B_ID, STUDENT_CREDENTIALS).statusCode());
    }

    @Test
    void residentCanQueryAvailabilityOnlyInOwnDormitory() throws Exception {
        String availabilityPath = "/api/availability?machineId=" + MACHINE_ID
                + "&date=" + bookingDate + "&dormitoryId=";
        assertEquals(200, getApiResponse(availabilityPath + DORMITORY_A_ID, STUDENT_CREDENTIALS).statusCode());
        assertEquals(403, getApiResponse(availabilityPath + DORMITORY_B_ID, STUDENT_CREDENTIALS).statusCode());
    }

    @Nested
    class DurationSettings {
        private ReservationSettings originalA;
        private ReservationSettings originalB;

        @BeforeEach
        void startBothDormitoriesAtSixtyMinutes() {
            originalA = settings.findForDormitory(DORMITORY_A_ID);
            originalB = settings.findForDormitory(DORMITORY_B_ID);
            settings.updateReservationDuration(DORMITORY_A_ID, 60);
            settings.updateReservationDuration(DORMITORY_B_ID, 60);
        }

        @AfterEach
        void restoreOriginalDurations() {
            if (originalA != null) settings.updateReservationDuration(DORMITORY_A_ID, originalA.getDurationMinutes());
            if (originalB != null) settings.updateReservationDuration(DORMITORY_B_ID, originalB.getDurationMinutes());
        }

        @Test
        void residentCannotChangeReservationDuration() throws Exception {
            assertEquals(403, changeDurationAs(STUDENT_CREDENTIALS, DORMITORY_A_ID, 90));
            assertEquals(60, settings.findForDormitory(DORMITORY_A_ID).getDurationMinutes());
        }

        @Test
        void administratorCannotChangeAnotherDormitoryDuration() throws Exception {
            assertEquals(403, changeDurationAs(ADMIN_CREDENTIALS, DORMITORY_B_ID, 90));
            assertEquals(60, settings.findForDormitory(DORMITORY_B_ID).getDurationMinutes());
        }

        @Test
        void acceptsMaximumDurationAndRejectsOneMinuteMore() throws Exception {
            assertEquals(200, changeDurationAs(ADMIN_CREDENTIALS, DORMITORY_A_ID, 120));
            assertEquals(400, changeDurationAs(ADMIN_CREDENTIALS, DORMITORY_A_ID, 121));
            assertEquals(120, settings.findForDormitory(DORMITORY_A_ID).getDurationMinutes());
        }

        @Test
        void durationChangeAffectsOnlyNewBookingsInOwnDormitory() throws Exception {
            assertEquals(200, changeDurationAs(ADMIN_CREDENTIALS, DORMITORY_A_ID, 90));
            assertEquals(90, settings.findForDormitory(DORMITORY_A_ID).getDurationMinutes());
            assertEquals(60, settings.findForDormitory(DORMITORY_B_ID).getDurationMinutes());

            LocalDateTime start = firstCommonStart();
            Reservation bookingA = service.createReservation(studentA, machineA, start);
            Reservation bookingB = null;
            try {
                bookingB = service.createReservation(studentB, machineB, start);
                assertEquals(start.plusMinutes(90), bookingA.getEndTime());
                assertEquals(start.plusMinutes(60), bookingB.getEndTime());
            } finally {
                repository.delete(bookingA);
                if (bookingB != null) repository.delete(bookingB);
            }
        }
    }

    @Test
    void availabilityRejectsImpossibleDate() throws Exception {
        String path = "/api/availability?machineId=" + MACHINE_ID + "&date=2031-02-30";
        HttpResponse<String> response = getApiResponse(path, STUDENT_CREDENTIALS);

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("Netinkama data."));
    }

    @Test
    void bookingRejectsInvalidClockTime() throws Exception {
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        String form = "machineId=" + MACHINE_ID + "&date=" + bookingDate;

        HttpResponse<String> invalidClockTime = postForm("/reservations", cookie, formWithTime(form, "24:00"));
        assertEquals(400, invalidClockTime.statusCode());
        assertTrue(invalidClockTime.body().contains("Netinkamas laikas."));
    }

    @Test
    void bookingRejectsStartOutsideAllowedStep() throws Exception {
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        String form = "machineId=" + MACHINE_ID + "&date=" + bookingDate;

        HttpResponse<String> outsideStartStep = postForm("/reservations", cookie, formWithTime(form, "13:33"));
        assertEquals(400, outsideStartStep.statusCode());
        assertTrue(outsideStartStep.body().contains("kas " + ReservationSettings.START_STEP_MINUTES + " min."));
    }

    @Test
    void bookingRemovesStartFromAvailability() throws Exception {
        LocalDateTime start = firstAvailableStart(bookingDate);
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        String machineAndDate = "machineId=" + MACHINE_ID + "&date=" + bookingDate;
        String reservationForm = formWithTime(machineAndDate, start.toLocalTime().toString());
        assertTrue(availableTimesOn(bookingDate).contains(start.toString()));

        try {
            assertEquals(200, postForm("/reservations", cookie, reservationForm).statusCode());
            assertFalse(availableTimesOn(bookingDate).contains(start.toString()));
        } finally {
            deleteStudentBookingsAt(start);
        }
    }

    @Test
    void cancellationRestoresStartToAvailability() throws Exception {
        LocalDateTime start = firstAvailableStart(bookingDate);
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        Reservation booking = service.createReservation(studentA, machineA, start);
        try {
            assertFalse(availableTimesOn(bookingDate).contains(start.toString()));
            HttpResponse<String> cancellation = postForm("/cancel", cookie, "reservationId=" + booking.getId());

            assertEquals(200, cancellation.statusCode());
            assertTrue(availableTimesOn(bookingDate).contains(start.toString()));
        } finally {
            repository.delete(booking);
        }
    }

    @Test
    void residentReservationListIncludesBookingUntilCancellation() throws Exception {
        LocalDateTime start = firstAvailableStart(bookingDate);
        Reservation booking = service.createReservation(studentA, machineA, start);
        try {
            assertTrue(residentReservationIds().contains(booking.getId()));
            service.cancelReservation(studentA, booking.getId());
            assertFalse(residentReservationIds().contains(booking.getId()));
        } finally {
            repository.delete(booking);
        }
    }

    @Test
    void bookingRejectsAlreadyReservedTime() throws Exception {
        LocalDate date = bookingDate.plusDays(1);
        LocalDateTime start = firstAvailableStart(date);
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        String machineAndDate = "machineId=" + MACHINE_ID + "&date=" + date;
        String form = formWithTime(machineAndDate, start.toLocalTime().toString());

        try {
            assertEquals(200, postForm("/reservations", cookie, form).statusCode());
            HttpResponse<String> duplicate = postForm("/reservations", cookie, form);

            assertEquals(400, duplicate.statusCode());
            assertTrue(duplicate.body().contains("Pasirinktas laikas jau užimtas."));
            assertEquals(1, studentBookingsAt(start).size());
        } finally {
            deleteStudentBookingsAt(start);
        }
    }

    @Test
    void logoutInvalidatesSessionCookie() throws Exception {
        String cookie = signInAndGetCookie(STUDENT_CREDENTIALS);
        HttpRequest home = HttpRequest.newBuilder(URI.create(base + "/"))
                .header("Cookie", cookie).GET().build();
        assertEquals(200, client.send(home, HttpResponse.BodyHandlers.discarding()).statusCode());

        HttpResponse<String> logout = postForm("/logout", cookie, "");
        assertEquals(303, logout.statusCode());
        assertEquals("/login", logout.headers().firstValue("Location").orElseThrow());

        HttpResponse<Void> afterLogout = client.send(home, HttpResponse.BodyHandlers.discarding());
        assertEquals(303, afterLogout.statusCode());
        assertEquals("/login", afterLogout.headers().firstValue("Location").orElseThrow());
    }

    @Test
    void apiUsesBasicCredentialsIndependentlyOfBrowserSession() throws Exception {
        String cookieA = signInAndGetCookie(STUDENT_CREDENTIALS);
        String credentialsB = "student_2_101:student_demo";
        String reservationsB = "/api/reservations?dormitoryId=" + DORMITORY_B_ID;
        String availabilityB = "/api/availability?dormitoryId=" + DORMITORY_B_ID
                + "&machineId=" + MACHINE_ID + "&date=" + bookingDate;

        for (String path : List.of(reservationsB, availabilityB)) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .header("Cookie", cookieA).GET();
            assertEquals(401, client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode(), path);

            request.header("Authorization", basicAuthorization(credentialsB));
            assertEquals(200, client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode(), path);
        }
    }

    private LocalDateTime firstAvailableStart(LocalDate date) {
        List<LocalDateTime> starts = service.getAvailableStartTimes(studentA, machineA, date);
        assertFalse(starts.isEmpty(), "Bandymo dieną reikia laisvo laiko A bendrabutyje.");
        return starts.getFirst();
    }

    private LocalDateTime firstCommonStart() {
        List<LocalDateTime> startsA = service.getAvailableStartTimes(studentA, machineA, bookingDate);
        List<LocalDateTime> startsB = service.getAvailableStartTimes(studentB, machineB, bookingDate);
        for (LocalDateTime start : startsA) {
            if (startsB.contains(start)) return start;
        }
        throw new AssertionError("Bandymui reikia abiejuose bendrabučiuose laisvo laiko.");
    }

    private List<Reservation> studentBookingsAt(LocalDateTime start) {
        List<Reservation> bookings = new ArrayList<>();
        for (Reservation booking : repository.findByDormitoryId(DORMITORY_A_ID)) {
            if (booking.getUserId() == STUDENT_ID && booking.getWashingMachineId() == MACHINE_ID
                    && booking.getStartTime().equals(start)) {
                bookings.add(booking);
            }
        }
        return bookings;
    }

    private void deleteStudentBookingsAt(LocalDateTime start) {
        for (Reservation booking : studentBookingsAt(start)) {
            repository.delete(booking);
        }
    }

    private List<String> availableTimesOn(LocalDate date) throws Exception {
        String path = "/api/availability?machineId=" + MACHINE_ID + "&date=" + date;
        List<String> times = new ArrayList<>();
        for (JsonElement time : residentApiList(path)) {
            assertTrue(time.isJsonPrimitive() && time.getAsJsonPrimitive().isString(),
                    "Kiekvienas pradžios laikas turi būti JSON eilutė.");
            times.add(time.getAsString());
        }
        return times;
    }

    private List<Integer> residentReservationIds() throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (JsonElement reservation : residentApiList("/api/reservations")) {
            JsonPrimitive id = reservation.getAsJsonObject().getAsJsonPrimitive("id");
            assertTrue(id != null && id.isNumber(), "Rezervacijos ID turi būti JSON skaičius.");
            ids.add(Integer.parseInt(id.getAsString()));
        }
        return ids;
    }

    private JsonArray residentApiList(String path) throws Exception {
        HttpResponse<String> response = getApiResponse(path, STUDENT_CREDENTIALS);
        assertEquals(200, response.statusCode());
        return JsonParser.parseString(response.body()).getAsJsonArray();
    }

    private HttpResponse<String> getApiResponse(String path, String credentials) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path)).GET();
        if (credentials != null) {
            request.header("Authorization", basicAuthorization(credentials));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int changeDurationAs(String credentials, int dormitoryId, int minutes) throws Exception {
        String form = "dormitoryId=" + dormitoryId + "&minutes=" + minutes;
        return postForm("/admin/settings", signInAndGetCookie(credentials), form).statusCode();
    }

    private HttpResponse<String> postForm(String path, String cookie, String form) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form));
        if (cookie != null) request.header("Cookie", cookie);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String formWithTime(String form, String time) {
        return form + "&time=" + URLEncoder.encode(time, StandardCharsets.UTF_8);
    }

    private String signInAndGetCookie(String credentials) throws Exception {
        String[] loginAndPassword = credentials.split(":", 2);
        String form = "login=" + loginAndPassword[0] + "&password=" + loginAndPassword[1];
        HttpResponse<String> response = postForm("/login", null, form);
        assertEquals(303, response.statusCode());
        return response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
    }

    private static String basicAuthorization(String credentials) {
        return "Basic " + Base64.getEncoder().encodeToString(
                credentials.getBytes(StandardCharsets.UTF_8));
    }
}
