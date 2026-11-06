package kz.samat.smarthealth.clinicservice.exception;

import org.springframework.http.HttpStatus;

/** The request clashes with the current state, such as a second pending request for the same doctor and clinic. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
