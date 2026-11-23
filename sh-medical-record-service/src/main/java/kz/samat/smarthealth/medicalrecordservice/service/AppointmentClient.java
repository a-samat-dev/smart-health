package kz.samat.smarthealth.medicalrecordservice.service;

import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.config.ServicesProperties;
import kz.samat.smarthealth.medicalrecordservice.exception.AppointmentNotFoundException;
import kz.samat.smarthealth.medicalrecordservice.exception.ForbiddenException;
import kz.samat.smarthealth.medicalrecordservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.AppointmentDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;

/**
 * Calls sh-appointment-service directly, not through the gateway. Connection errors and 5xx responses are
 * retried with backoff, and a circuit breaker stops calling while the service keeps failing. Either way the
 * caller gets a 503.
 */
@Slf4j
@Component
public class AppointmentClient {

    private static final String SERVICE_NAME = "appointment-service";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public AppointmentClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                             CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.appointmentService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    /**
     * Asks on the user's behalf, so sh-appointment-service applies its own rule: only the visit's two people and
     * the patient's guardians.
     */
    public AppointmentDto getAppointment(UUID id, UUID userId) {
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.get()
                        .uri("/api/v1/appointments/{id}", id)
                        .header(USER_ID_HEADER, userId.toString())
                        .retrieve()
                        .body(AppointmentDto.class)),
                failure -> {
                    if (failure instanceof HttpClientErrorException.NotFound) {
                        throw new AppointmentNotFoundException(id);
                    }
                    if (failure instanceof HttpClientErrorException.Forbidden) {
                        throw new ForbiddenException("This is not your appointment");
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("Appointment service");
                });
    }
}
