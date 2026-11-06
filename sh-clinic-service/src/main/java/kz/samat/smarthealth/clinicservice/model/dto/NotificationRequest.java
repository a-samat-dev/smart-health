package kz.samat.smarthealth.clinicservice.model.dto;

import java.util.UUID;

/** A notification for sh-notification-service to show the user; link is a web app path, such as /clinics/{id}. */
public record NotificationRequest(UUID userId, String type, String title, String message, String link) {
}
