package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

/** A doctor's hours at a clinic, from sh-clinic-service. */
public record ClinicScheduleDto(UUID clinicId, String clinicName, String clinicStatus, UUID doctorId,
                                WorkingHours workingHours, Set<DayOfWeek> daysOff, String timeZone) {

    /** In the clinic's time zone. */
    public record WorkingHours(LocalTime start, LocalTime end) {
    }

    public boolean isActive() {
        return "ACTIVE".equals(clinicStatus);
    }

    public Schedule schedule() {
        return new Schedule(clinicId, clinicName, workingHours.start(), workingHours.end(), daysOff, timeZone);
    }
}
