package kz.samat.smarthealth.notificationservice.model.dto;

import java.util.UUID;
import java.time.Instant;

/**
 * A medical record that a doctor saved, read from RabbitMQ. sh-medical-record-service sends the whole record; this
 * service only needs to know whose it is and which visit it belongs to.
 */
public record MedicalRecordSavedMessage(
        UUID id,
        UUID appointmentId,
        UUID doctorId,
        /* The visit's patient, who is asked whether to analyze the record. */
        UUID clientId,
        String recommendation,
        Instant updatedAt) {

    /** Whether it has what a notification needs. */
    public boolean isComplete() {
        return id != null && appointmentId != null && clientId != null && updatedAt != null;
    }
}
