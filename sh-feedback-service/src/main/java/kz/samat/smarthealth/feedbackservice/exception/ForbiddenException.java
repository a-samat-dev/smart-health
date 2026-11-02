package kz.samat.smarthealth.feedbackservice.exception;

import org.springframework.http.HttpStatus;

/** The caller is signed in but may not act on this resource, such as another user's feedback. */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
