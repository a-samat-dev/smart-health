package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What sh-medical-record-analyzer found in a visit's medical record, read from RabbitMQ. */
public record MedicalRecordAnalyzedMessage(
        UUID medicalRecordId,
        UUID appointmentId,
        UUID doctorId,
        UUID clientId,
        /* LOW, MEDIUM or HIGH. */
        String riskLevel,
        String summary,
        List<String> recommendations,
        Instant analyzedAt) {

    /** Whether it has what storing the analysis needs. */
    public boolean isComplete() {
        return medicalRecordId != null && summary != null && !summary.isBlank();
    }
}
