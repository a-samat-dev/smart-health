package kz.samat.smarthealth.userservice.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param notificationService base URL of sh-notification-service, called directly rather than through the
 *                            gateway, told about guardian requests and their answers
 * @param doctorService       base URL of sh-doctor-service, told when a doctor changes their name, as it keeps
 *                            doctors' names to search and sort them
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String notificationService, @NotBlank String doctorService) {
}
