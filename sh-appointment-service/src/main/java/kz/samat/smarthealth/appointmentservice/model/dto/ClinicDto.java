package kz.samat.smarthealth.appointmentservice.model.dto;

import java.util.UUID;

/** The parts of a clinic from sh-clinic-service that this service shows. */
public record ClinicDto(UUID id, String name) {
}
