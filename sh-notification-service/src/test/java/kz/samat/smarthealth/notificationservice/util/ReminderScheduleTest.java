package kz.samat.smarthealth.notificationservice.util;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import kz.samat.smarthealth.notificationservice.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReminderScheduleTest {

    private final ZoneId zone = ZoneId.of("America/New_York");
    private final ZonedDateTime start = ZonedDateTime.of(2030, 3, 9, 9, 0, 0, 0, zone);

    @Test
    void dailyRecurrenceKeepsLocalTimeAcrossDaylightSavingAndIncludesTheEndDate() {
        var times = ReminderSchedule.occurrences(start.toInstant(), zone, LocalDate.of(2030, 3, 11), 1);
        assertThat(times).hasSize(3);
        assertThat(times.stream().map(time -> time.atZone(zone).getHour())).containsOnly(9);
        assertThat(times.get(1).getEpochSecond() - times.getFirst().getEpochSecond()).isEqualTo(23 * 3600);
    }

    @Test
    void supportsOneOffAndWeeklySchedules() {
        assertThat(ReminderSchedule.occurrences(start.toInstant(), zone, null, 1)).containsExactly(start.toInstant());
        assertThat(ReminderSchedule.occurrences(start.toInstant(), zone, start.toLocalDate().plusDays(14), 7)).hasSize(3);
    }

    @Test
    void refusesInvalidRangesZonesAndUnboundedSeries() {
        assertThatThrownBy(() -> ReminderSchedule.zone("+05:00")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ReminderSchedule.occurrences(start.toInstant(), zone, start.toLocalDate().minusDays(1), 1))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ReminderSchedule.occurrences(start.toInstant(), zone, start.toLocalDate().plusDays(1000), 1))
                .isInstanceOf(BadRequestException.class);
    }
}
