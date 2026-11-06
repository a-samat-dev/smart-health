package kz.samat.smarthealth.notificationservice.controller;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.samat.smarthealth.notificationservice.config.OpenApiConfig;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationPageResponse;
import kz.samat.smarthealth.notificationservice.model.dto.NotificationResponse;
import kz.samat.smarthealth.notificationservice.model.dto.ReadRequest;
import kz.samat.smarthealth.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's own notifications. sh-api-gateway checks the access token and passes the caller's id in the
 * X-User-Id header, so this service must only be reachable through the gateway.
 */
@RestController
@RequestMapping(NotificationController.NOTIFICATIONS_PATH)
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Notifications", description = "What other services tell you, such as clinic invitations")
public class NotificationController {

    public static final String NOTIFICATIONS_PATH = "/api/v1/notifications";
    public static final String USER_ID_HEADER = "X-User-Id";

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "List your notifications",
            description = "Newest first, or only the unread ones; unreadCount counts all your unread notifications.")
    public NotificationPageResponse getNotifications(
            @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
            @RequestParam(defaultValue = "false") boolean unread,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return notificationService.getNotifications(currentUserId, unread, page, size);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Mark a notification read or unread", description = "{\"read\": true} or false. Only your own.")
    public NotificationResponse updateNotification(@PathVariable UUID id,
                                                   @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                                   @Valid @RequestBody ReadRequest request) {
        return notificationService.markRead(id, currentUserId, request.getRead());
    }

    @PatchMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Mark all your notifications read", description = "Send {\"read\": true}.")
    public void updateNotifications(@Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                    @Valid @RequestBody ReadRequest request) {
        if (request.getRead()) {
            notificationService.markAllRead(currentUserId);
        }
    }
}
