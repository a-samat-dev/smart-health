package kz.samat.smarthealth.userservice.model.dto;

import java.util.UUID;

/** A notification for sh-notification-service to show the user; link is a web app path, such as /dependents. */
public record NotificationRequest(UUID userId, String type, String title, String message, String link) {
}
