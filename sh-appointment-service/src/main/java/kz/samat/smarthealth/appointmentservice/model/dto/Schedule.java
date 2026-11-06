package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

/**
 * When a doctor sees patients at one place: their own practice, with clinicId null, or a clinic they work at.
 * The hours are in timeZone.
 */
public record Schedule(UUID clinicId, String clinicName, LocalTime start, LocalTime end, Set<DayOfWeek> daysOff,
                       String timeZone) {
}
