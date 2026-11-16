package kz.samat.smarthealth.notificationservice.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A button on a push notification. Tapping one with a path makes the app send that request through
 * sh-api-gateway, as the signed-in user; one without a path only dismisses the notification.
 *
 * @param id     tells the buttons apart, such as "yes"
 * @param label  the button's text
 * @param method the HTTP method, such as POST; null when there is no path
 * @param path   a gateway path, such as /notification-service/test/yes; the app only calls paths of the services
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PushAction(String id, String label, String method, String path) {

    /** A button that sends a request. */
    public static PushAction request(String id, String label, String method, String path) {
        return new PushAction(id, label, method, path);
    }

    /** A button that only dismisses the notification. */
    public static PushAction dismiss(String id, String label) {
        return new PushAction(id, label, null, null);
    }
}
