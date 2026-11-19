package kz.samat.smarthealth.notificationservice.exception;

import org.springframework.http.HttpStatus;

public class ReminderConflictException extends ApiException {
    public ReminderConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
