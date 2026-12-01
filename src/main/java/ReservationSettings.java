import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public record ReservationSettings(int durationMinutes, LocalTime opensAt, LocalTime closesAt) {
    static final int START_STEP_MINUTES = 30;

    public List<LocalTime> possibleStartTimes() {
        List<LocalTime> times = new ArrayList<>();
        int closingMinute = closesAt.getHour() * 60 + closesAt.getMinute();
        for (int minute = 0; minute + durationMinutes <= closingMinute; minute += START_STEP_MINUTES) {
            LocalTime start = LocalTime.MIDNIGHT.plusMinutes(minute);
            if (!start.isBefore(opensAt)) {
                times.add(start);
            }
        }
        return times;
    }
}
