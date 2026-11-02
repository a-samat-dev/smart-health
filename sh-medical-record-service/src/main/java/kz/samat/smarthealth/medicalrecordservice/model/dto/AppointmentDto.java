package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.UUID;

/** The parts of an appointment from sh-appointment-service that this service uses. */
public record AppointmentDto(UUID id, UUID doctorId, UUID clientId, Instant startTime) {
}
