package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentStatus;
import lombok.Data;

@Data
public class AppointmentResponse {

    private UUID id;

    private UUID doctorId;

    /** From sh-doctor-service; null while it cannot be reached. */
    private String doctorName;

    private UUID clientId;

    /** From sh-user-service; null while it cannot be reached. */
    private String clientName;

    private Integer specializationId;

    /** From sh-doctor-service; null while it cannot be reached. */
    private String specializationName;

    /** Where the visit is: a clinic, or null for the doctor's own practice. */
    private UUID clinicId;

    /** From sh-clinic-service; null while it cannot be reached. */
    private String clinicName;

    private Instant startTime;

    private Instant endTime;

    private String notes;

    private AppointmentStatus status;

    private Instant createdAt;

    private Instant updatedAt;
}
