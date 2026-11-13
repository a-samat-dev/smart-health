package kz.samat.smarthealth.notificationservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What sh-medical-record-analyzer found in a visit's medical record, read from RabbitMQ. */
public record MedicalRecordAnalyzedMessage(
        UUID medicalRecordId,
        UUID appointmentId,
        UUID doctorId,
        /* The visit's patient, who is told about the analysis. */
        UUID clientId,
        /* LOW, MEDIUM or HIGH. */
        String riskLevel,
        String summary,
        List<String> recommendations,
        Instant analyzedAt) {

    /** Whether it has what a notification needs. */
    public boolean isComplete() {
        return medicalRecordId != null && appointmentId != null && clientId != null
                && summary != null && !summary.isBlank();
    }
}
