package kz.samat.smarthealth.userservice.exception;

import org.springframework.http.HttpStatus;

/** Input that the field annotations cannot reject, such as an upload that is not an image. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
