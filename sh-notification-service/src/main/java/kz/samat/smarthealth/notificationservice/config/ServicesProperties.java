package kz.samat.smarthealth.notificationservice.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Base URLs of the services this one calls directly, rather than through the gateway.
 *
 * @param appointmentService sh-appointment-service, to verify that a linked appointment belongs to the patient
 * @param userService        sh-user-service, for the language each user reads their notifications in
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String appointmentService, @NotBlank String userService) {
}
