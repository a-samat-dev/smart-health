package kz.samat.smarthealth.medicalrecordservice.exception;

import org.springframework.http.HttpStatus;

/** The request clashes with the resource's current state, such as an analysis that is already running. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
