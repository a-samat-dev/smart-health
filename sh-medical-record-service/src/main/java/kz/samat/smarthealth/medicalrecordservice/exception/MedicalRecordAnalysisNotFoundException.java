package kz.samat.smarthealth.medicalrecordservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

/** The visit's patient has not asked for its medical record to be analyzed. */
public class MedicalRecordAnalysisNotFoundException extends ApiException {

    public MedicalRecordAnalysisNotFoundException(UUID appointmentId) {
        super(HttpStatus.NOT_FOUND, "The medical record of appointment " + appointmentId + " has not been analyzed");
    }
}
