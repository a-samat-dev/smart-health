package kz.samat.smarthealth.feedbackservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class FeedbackNotFoundException extends ApiException {

    public FeedbackNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Feedback " + id + " not found");
    }
}
