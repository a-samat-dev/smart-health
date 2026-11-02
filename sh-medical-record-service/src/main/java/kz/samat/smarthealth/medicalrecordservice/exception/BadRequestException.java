package kz.samat.smarthealth.medicalrecordservice.exception;

import org.springframework.http.HttpStatus;

/** Input that passes the field checks but cannot be used, such as a file of the wrong kind. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
