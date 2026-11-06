package kz.samat.smarthealth.feedbackservice.model.dto;

import java.util.List;
import java.util.UUID;

/** The parts of a clinic from sh-clinic-service that this service uses. */
public record ClinicDto(UUID id, String name, String status, List<UUID> adminIds) {

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
