package kz.samat.smarthealth.medicalrecordservice.model.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Raised when the patient asks for their medical record to be analyzed. MedicalRecordEventPublisher sends the whole
 * record, as the API returns it, to RabbitMQ for sh-medical-record-analyzer.
 */
public record MedicalRecordAnalysisRequestedMessage(
        MedicalRecordResponse medicalRecord,
        UUID requestId,
        Instant requestedAt,
        String timeZone) {
}
