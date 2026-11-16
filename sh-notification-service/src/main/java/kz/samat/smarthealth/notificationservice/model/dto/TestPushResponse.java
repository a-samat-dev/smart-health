package kz.samat.smarthealth.notificationservice.model.dto;

import java.util.UUID;

/** Who the test push notification went to, and to how many of their phones. */
public record TestPushResponse(UUID userId, int devices) {
}
