package kz.samat.smarthealth.medicalrecordservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

/** The visit's doctor has not written anything for it yet. */
public class MedicalRecordNotFoundException extends ApiException {

    public MedicalRecordNotFoundException(UUID appointmentId) {
        super(HttpStatus.NOT_FOUND, "Appointment " + appointmentId + " has no medical record yet");
    }
}
