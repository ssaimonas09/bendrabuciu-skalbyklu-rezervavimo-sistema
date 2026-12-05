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

    public List<LocalTime> possibleStartTimes() {
        List<LocalTime> times = new ArrayList<>();
        int closingMinute = closingTime.getHour() * 60 + closingTime.getMinute();
        for (int minute = 0; minute + durationMinutes <= closingMinute; minute += START_STEP_MINUTES) {
            LocalTime start = LocalTime.MIDNIGHT.plusMinutes(minute);
            if (!start.isBefore(openingTime)) {
                times.add(start);
            }
        }
        return times;
    }
}
