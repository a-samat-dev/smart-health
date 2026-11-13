package kz.samat.smarthealth.medicalrecordservice.model.dto;

/**
 * Raised each time a doctor saves a medical record. MedicalRecordEventPublisher sends the whole record, as the API
 * returns it, to RabbitMQ, for sh-notification-service to ask the patient whether to analyze it.
 */
public record MedicalRecordSavedMessage(MedicalRecordResponse medicalRecord) {
}
