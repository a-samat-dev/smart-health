package kz.samat.smarthealth.appointmentservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentStatus;
import lombok.Data;

@Data
public class AppointmentResponse {

    private UUID id;

    private UUID doctorId;

    private String doctorName;

    private UUID clientId;

    private String clientName;

    private Integer specializationId;

    private String specializationName;

    /** Where the visit is: a clinic, or null for the doctor's own practice. */
    private UUID clinicId;

    private String clinicName;

    private Instant startTime;

    private Instant endTime;

    private String notes;

    private AppointmentStatus status;

    /** Advice for the patient from sh-dummy-appointment-recommender; null until it writes one. */
    private String recommendation;

    private Instant recommendedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
