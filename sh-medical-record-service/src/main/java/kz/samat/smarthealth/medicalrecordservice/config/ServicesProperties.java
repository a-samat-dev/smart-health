package kz.samat.smarthealth.medicalrecordservice.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Base URLs of the services this one calls directly, rather than through the gateway.
 *
 * @param appointmentService sh-appointment-service, to check a visit's doctor and start time
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String appointmentService) {
}
