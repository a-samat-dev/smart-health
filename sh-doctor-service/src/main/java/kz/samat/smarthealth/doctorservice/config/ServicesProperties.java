package kz.samat.smarthealth.doctorservice.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param userService         base URL of sh-user-service, called directly rather than through the gateway
 * @param notificationService base URL of sh-notification-service, told when an administrator approves or
 *                            deactivates a doctor
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String userService, @NotBlank String notificationService) {
}
