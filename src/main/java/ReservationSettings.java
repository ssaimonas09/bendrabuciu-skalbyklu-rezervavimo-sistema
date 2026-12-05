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

    public boolean isAllowedStartTime(LocalTime start) {
        int minutesSinceMidnight = start.getHour() * 60 + start.getMinute();
        return minutesSinceMidnight % START_STEP_MINUTES == 0
                && start.getSecond() == 0 && start.getNano() == 0;
    }

    public LocalDateTime calculateEndTime(LocalDateTime start) {
        return start.plusMinutes(durationMinutes);
    }

    public List<LocalTime> possibleStartTimes() {
        List<LocalTime> times = new ArrayList<>();
        int openingMinute = openingTime.toSecondOfDay() / 60;
        int lastStartMinute = closingTime.toSecondOfDay() / 60 - durationMinutes;
        for (int minute = openingMinute; minute <= lastStartMinute; minute++) {
            LocalTime start = LocalTime.MIDNIGHT.plusMinutes(minute);
            if (!start.isBefore(openingTime) && isAllowedStartTime(start)) {
                times.add(start);
            }
        }
        return times;
    }
}
