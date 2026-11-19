package kz.samat.smarthealth.notificationservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

@Data
public class NotificationResponse {

    private UUID id;

    private String type;

    private String title;

    private String message;

    private String link;

    private boolean read;

    private Instant createdAt;

    private UUID appointmentId;

    private UUID seriesId;

    private Instant scheduledAt;

    private Instant sentAt;

    private String timeZone;
}
