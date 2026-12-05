import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class ReservationSettings {
    static final int START_STEP_MINUTES = 30;
    static final int MIN_DURATION_MINUTES = 1;
    static final int MAX_DURATION_MINUTES = 960;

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
        return start.plusMinutes(durationMinutes);
    }

    public List<LocalTime> possibleStartTimes() {
        List<LocalTime> times = new ArrayList<>();
        long workingMinutes = Duration.between(openingTime, closingTime).toMinutes();
        if (durationMinutes < MIN_DURATION_MINUTES
                || durationMinutes > MAX_DURATION_MINUTES
                || durationMinutes > workingMinutes) {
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
}
