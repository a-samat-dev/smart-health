package kz.samat.smarthealth.clinicservice.model.dto;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.SortedSet;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import lombok.Data;

/** A doctor working at a clinic, with their hours there. */
@Data
public class ClinicDoctorResponse {

    private UUID clinicId;

    private String clinicName;

    private ClinicStatus clinicStatus;

    private AddressDto clinicAddress;

    private UUID doctorId;

    /** From sh-doctor-service; null while it cannot be reached. */
    private String doctorName;

    /** Such as "Cardiologist, Dermatologist", from sh-doctor-service; null while it cannot be reached. */
    private String specializations;

    private WorkingHoursDto workingHours;

    private SortedSet<DayOfWeek> daysOff;

    /** The clinic's; the working hours are in it. */
    private String timeZone;

    /** When the doctor joined. */
    private Instant createdAt;
}
