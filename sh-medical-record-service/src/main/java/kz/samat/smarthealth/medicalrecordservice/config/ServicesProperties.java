package kz.samat.smarthealth.medicalrecordservice.config;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Base URLs of the services this one calls directly, rather than through the gateway.
 *
 * @param appointmentService      sh-appointment-service, to check a visit's doctor and start time
 * @param documentAnalyzer        sh-document-analyzer, which analyzes the documents users upload
 * @param documentAnalyzerTimeout how long to wait for one analysis, which reads every page with AI
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(@NotBlank String appointmentService, @NotBlank String documentAnalyzer,
                                 @NotNull Duration documentAnalyzerTimeout) {
}
