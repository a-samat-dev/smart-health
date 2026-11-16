package kz.samat.smarthealth.notificationservice.exception;

import org.springframework.http.HttpStatus;

/** No Firebase service account key was given, so push notifications cannot be sent. */
public class PushNotConfiguredException extends ApiException {

    public PushNotConfiguredException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Push notifications are not configured: set FIREBASE_CREDENTIALS_PATH");
    }
}
