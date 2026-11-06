package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.DayOfWeek;
import java.util.SortedSet;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;

/** For sh-appointment-service: when a doctor sees patients at a clinic, to cut into slots. */
public record ClinicScheduleResponse(UUID clinicId, String clinicName, ClinicStatus clinicStatus, UUID doctorId,
                                     WorkingHoursDto workingHours, SortedSet<DayOfWeek> daysOff, String timeZone) {
}
