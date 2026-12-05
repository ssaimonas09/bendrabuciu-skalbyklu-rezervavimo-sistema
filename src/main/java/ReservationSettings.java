import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class ReservationSettings {
    static final int START_STEP_MINUTES = 30;
    static final int MIN_DURATION_MINUTES = 1;
    static final int MAX_DURATION_MINUTES = 120;

    private final int durationMinutes;
    private final LocalTime openingTime;
    private final LocalTime closingTime;

    public ReservationSettings(int durationMinutes, LocalTime openingTime, LocalTime closingTime) {
        this.durationMinutes = durationMinutes;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public LocalTime getOpeningTime() {
        return openingTime;
    }

    public LocalTime getClosingTime() {
        return closingTime;
    }

    public boolean matchesStartStep(LocalTime start) {
        return start.getMinute() % START_STEP_MINUTES == 0
                && start.getSecond() == 0 && start.getNano() == 0;
    }

    public LocalDateTime calculateEndTime(LocalDateTime start) {
        if (!isAllowedDuration(durationMinutes)) {
            throw new IllegalArgumentException("Administratorius gali nustatyti rezervacijos trukmę nuo %d iki %d min."
                    .formatted(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES));
        }
        return start.plusMinutes(durationMinutes);
    }

    public List<LocalTime> possibleStartTimes() {
        List<LocalTime> times = new ArrayList<>();
        long workingMinutes = Duration.between(openingTime, closingTime).toMinutes();
        if (!isAllowedDuration(durationMinutes) || durationMinutes > workingMinutes) {
            return times;
        }

        LocalTime lastStart = closingTime.minusMinutes(durationMinutes);
        LocalTime start = openingTime;
        while (!start.isAfter(lastStart)) {
            if (matchesStartStep(start)) {
                times.add(start);
            }
            start = start.plusMinutes(1);
        }
        return times;
    }

    static boolean isAllowedDuration(int minutes) {
        return minutes >= MIN_DURATION_MINUTES && minutes <= MAX_DURATION_MINUTES;
    }
}
