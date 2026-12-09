package kz.samat.smarthealth.notificationservice.model.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A recommendation that sh-dummy-appointment-recommender wrote for a visit, onto its medical record, read from
 * RabbitMQ. It sends the appointment's columns with the recommendation; this service only needs whose it is, the
 * visit and the recommendation.
 */
public record AppointmentRecommendationSavedMessage(
        /* The appointment's id. */
        UUID id,
        /* The visit's patient, who is told about the recommendation. */
        UUID clientId,
        String recommendation,
        Instant recommendedAt) {

    /** Whether it has what a notification needs. */
    public boolean isComplete() {
        return id != null && clientId != null && recommendedAt != null
                && recommendation != null && !recommendation.isBlank();
    }
}
