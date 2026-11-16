package kz.samat.smarthealth.notificationservice.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

/** The user has no phone registered for push notifications. */
public class DeviceNotFoundException extends ApiException {

    public DeviceNotFoundException(UUID userId) {
        super(HttpStatus.NOT_FOUND, "User " + userId + " has no device registered for push notifications");
    }
}
