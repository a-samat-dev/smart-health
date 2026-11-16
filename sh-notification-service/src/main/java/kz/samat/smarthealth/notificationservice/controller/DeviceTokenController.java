package kz.samat.smarthealth.notificationservice.controller;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.samat.smarthealth.notificationservice.config.OpenApiConfig;
import kz.samat.smarthealth.notificationservice.model.dto.DeviceTokenRequest;
import kz.samat.smarthealth.notificationservice.service.PushNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;

/** The phones a patient gets push notifications on. The mobile app registers its token after sign-in. */
@RestController
@RequestMapping("/api/v1/device-tokens")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Device tokens", description = "The phones that get your push notifications (Android, patients only)")
public class DeviceTokenController {

    public static final String USER_ROLES_HEADER = "X-User-Roles";

    private final PushNotificationService pushNotificationService;

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Register this phone for push notifications",
            description = "The Firebase Cloud Messaging token of the app. Patients only; registering again is harmless.")
    public void createDeviceToken(@Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId,
                                  @Parameter(hidden = true) @RequestHeader(value = USER_ROLES_HEADER, defaultValue = "")
                                  List<String> roles,
                                  @Valid @RequestBody DeviceTokenRequest request) {
        pushNotificationService.registerDevice(currentUserId, roles, request.getToken());
    }

    @DeleteMapping("/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Stop push notifications to this phone", description = "As when you sign out on it.")
    public void deleteDeviceToken(@PathVariable String token,
                                  @Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        pushNotificationService.unregisterDevice(currentUserId, token);
    }
}
