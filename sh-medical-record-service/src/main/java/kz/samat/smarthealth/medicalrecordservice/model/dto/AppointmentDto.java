package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * The parts of an appointment from sh-appointment-service that this service uses. status is one of RESERVED,
 * BOOKED, CANCELLED_BY_PATIENT, CANCELLED_BY_DOCTOR or COMPLETED.
 */
public record AppointmentDto(UUID id, UUID doctorId, UUID clientId, Instant startTime, String status) {

    /** A cancelled appointment stays in sh-appointment-service, but no visit took place. */
    public boolean isCancelled() {
        return status != null && status.startsWith("CANCELLED");
    }
}
