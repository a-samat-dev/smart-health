package kz.samat.smarthealth.notificationservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The analyzer's structured result plus the request and record version it belongs to. */
public record MedicalRecordAnalyzedMessage(
        UUID requestId,
        UUID medicalRecordId,
        UUID appointmentId,
        UUID doctorId,
        UUID clientId,
        Instant recordUpdatedAt,
        Instant requestedAt,
        String recommendation,
        List<Reminder> notifications,
        Instant analyzedAt,
        String timeZone) {

    public record Reminder(Instant datetime, String text) {
        public boolean isComplete() {
            return datetime != null && text != null && !text.isBlank() && text.length() <= 1000;
        }
    }

    public boolean isComplete() {
        return requestId != null && medicalRecordId != null && appointmentId != null && doctorId != null
                && clientId != null && recordUpdatedAt != null && requestedAt != null && analyzedAt != null
                && recommendation != null && !recommendation.isBlank() && recommendation.length() <= 4000
                && notifications != null && notifications.size() <= 1000
                && (timeZone == null || java.time.ZoneId.getAvailableZoneIds().contains(timeZone))
                && notifications.stream().allMatch(reminder -> reminder != null && reminder.isComplete());
    }
}
