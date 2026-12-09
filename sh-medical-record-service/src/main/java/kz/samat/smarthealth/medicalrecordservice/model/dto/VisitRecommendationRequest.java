package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Advice for the patient after a visit, from sh-dummy-appointment-recommender. The visit's doctor and patient
 * come with it, as the recommender read them from the appointment, so a record can be created for a visit that
 * has none yet.
 */
public record VisitRecommendationRequest(@NotNull UUID doctorId,
                                         @NotNull UUID clientId,
                                         @NotBlank @Size(max = 4000) String recommendation) {
}
