package kz.samat.smarthealth.clinicservice.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Base URLs of the services this one calls directly, rather than through the gateway.
 *
 * @param userService         sh-user-service, to make a clinic's creator a CLINIC_ADMIN
 * @param doctorService       sh-doctor-service, to check a doctor is active and copy their name and hours
 * @param notificationService sh-notification-service, told about requests, answers and changes
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String userService, @NotBlank String doctorService,
                                 @NotBlank String notificationService) {
}
