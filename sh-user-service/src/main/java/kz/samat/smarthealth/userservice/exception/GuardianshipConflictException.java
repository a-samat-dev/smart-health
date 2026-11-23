package kz.samat.smarthealth.userservice.exception;

import org.springframework.http.HttpStatus;

/** The request breaks a guardianship limit, such as a third guardian, or asks the same person twice. */
public class GuardianshipConflictException extends ApiException {

    public GuardianshipConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
