package kz.samat.smarthealth.notificationservice.controller;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kz.samat.smarthealth.notificationservice.config.OpenApiConfig;
import kz.samat.smarthealth.notificationservice.exception.BadRequestException;
import kz.samat.smarthealth.notificationservice.model.dto.TestPushResponse;
import kz.samat.smarthealth.notificationservice.service.PushNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;

/** For trying out push notifications: a "Hello world" with Yes and No buttons, and the Yes the app sends back. */
@RestController
@RequestMapping("/test")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Test", description = "Trying out push notifications")
public class TestController {

    private final PushNotificationService pushNotificationService;

    @Value("${push.test-user-id:}")
    private String defaultUserId;

    @PostMapping
    @Operation(summary = "Send the test push notification",
            description = "To the patient userId, or else to the one TEST_PUSH_USER_ID names; 404 when they have no phone registered.")
    public TestPushResponse sendTest(@RequestParam(required = false) UUID userId) {
        if (userId == null) {
            if (defaultUserId.isBlank()) {
                throw new BadRequestException("Name the patient: userId, or set TEST_PUSH_USER_ID");
            }
            userId = UUID.fromString(defaultUserId.strip());
        }
        return pushNotificationService.sendTest(userId);
    }

    @PostMapping("/yes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Answer Yes to the test push notification", description = "The app sends it when you tap Yes.")
    public void acceptTest(@Parameter(hidden = true) @RequestHeader(USER_ID_HEADER) UUID currentUserId) {
        pushNotificationService.acceptTest(currentUserId);
    }
}
