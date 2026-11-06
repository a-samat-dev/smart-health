package kz.samat.smarthealth.feedbackservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

/** No active clinic with this id. */
public class ClinicNotFoundException extends ApiException {

    public ClinicNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Clinic " + id + " not found");
    }
}
