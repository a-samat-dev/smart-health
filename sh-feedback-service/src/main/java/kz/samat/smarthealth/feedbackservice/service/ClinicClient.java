package kz.samat.smarthealth.feedbackservice.service;

import java.util.UUID;

import kz.samat.smarthealth.feedbackservice.config.ServicesProperties;
import kz.samat.smarthealth.feedbackservice.exception.ClinicNotFoundException;
import kz.samat.smarthealth.feedbackservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.feedbackservice.model.dto.ClinicDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-clinic-service directly, not through the gateway. Connection errors and 5xx responses are retried
 * with backoff, and a circuit breaker stops calling while the service keeps failing. Either way the caller
 * gets a 503.
 */
@Slf4j
@Component
public class ClinicClient {

    private static final String SERVICE_NAME = "clinic-service";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public ClinicClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                        CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.clinicService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    /** Any clinic, whatever its status, with its admins. */
    public ClinicDto getClinic(UUID id) {
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.get()
                        .uri("/internal/v1/clinics/{id}", id)
                        .retrieve()
                        .body(ClinicDto.class)),
                failure -> {
                    if (failure instanceof HttpClientErrorException.NotFound) {
                        throw new ClinicNotFoundException(id);
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("Clinic service");
                });
    }
}
