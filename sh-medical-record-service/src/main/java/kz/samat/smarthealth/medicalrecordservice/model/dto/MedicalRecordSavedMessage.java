package kz.samat.smarthealth.medicalrecordservice.model.dto;

/**
 * Raised when a doctor changes or clears a recommendation. MedicalRecordEventPublisher sends the whole record, as the API
 * returns it, to RabbitMQ, for sh-notification-service to ask the patient whether to analyze it.
 */
public record MedicalRecordSavedMessage(MedicalRecordResponse medicalRecord) {
}
