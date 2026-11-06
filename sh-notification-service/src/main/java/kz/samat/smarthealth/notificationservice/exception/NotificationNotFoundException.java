package kz.samat.smarthealth.notificationservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

public class NotificationNotFoundException extends ApiException {

    public NotificationNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Notification " + id + " not found");
    }
}
