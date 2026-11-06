package kz.samat.smarthealth.clinicservice.model.dto;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;

/** For other services, such as sh-feedback-service: a clinic's name, status and admins. */
public record ClinicSummaryResponse(UUID id, String name, ClinicStatus status, List<UUID> adminIds) {
}
