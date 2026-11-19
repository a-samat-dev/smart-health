package kz.samat.smarthealth.notificationservice.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import kz.samat.smarthealth.notificationservice.exception.BadRequestException;

/** Recurrence uses calendar dates in the patient's zone, so daylight-saving changes preserve local time. */
public final class ReminderSchedule {

    public static final int MAX_OCCURRENCES = 1000;

    private ReminderSchedule() {
    }

    public static ZoneId zone(String name) {
        if (name == null || !ZoneId.getAvailableZoneIds().contains(name)) {
            throw new BadRequestException("Choose a valid IANA time zone");
        }
        return ZoneId.of(name);
    }

    public static List<Instant> occurrences(Instant start, ZoneId zone, LocalDate until, int everyDays) {
        if (everyDays < 1 || everyDays > 365) throw new BadRequestException("Repeat interval must be 1 to 365 days");
        var localStart = start.atZone(zone);
        if (until == null) return List.of(start);
        if (until.isBefore(localStart.toLocalDate())) throw new BadRequestException("End date must be on or after the start date");
        List<Instant> times = new ArrayList<>();
        for (LocalDate date = localStart.toLocalDate(); !date.isAfter(until); date = date.plusDays(everyDays)) {
            if (times.size() == MAX_OCCURRENCES) throw new BadRequestException("A series can contain at most 1000 notifications");
            times.add(date.atTime(localStart.toLocalTime()).atZone(zone).toInstant());
        }
        return times;
    }
}
