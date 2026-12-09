package kz.samat.smarthealth.userservice.service;

import java.util.Map;
import java.util.UUID;

import kz.samat.smarthealth.userservice.config.ServicesProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Tells sh-doctor-service a doctor's new name, with retries and a circuit breaker. sh-doctor-service keeps the
 * names of doctors so it can search and sort them. Best effort: a name that cannot be sent is logged, and the
 * user's own change is kept.
 */
@Slf4j
@Component
public class DoctorClient {

    private static final String SERVICE_NAME = "doctor-service";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public DoctorClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                        CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.doctorService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    public void updateName(UUID userId, String firstName, String lastName) {
        circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.put()
                        .uri("/internal/v1/doctors/{userId}/name", userId)
                        .body(Map.of("firstName", firstName, "lastName", lastName))
                        .retrieve()
                        .toBodilessEntity()),
                failure -> {
                    log.warn("Could not send doctor {}'s new name to {}: {}", userId, SERVICE_NAME, failure.toString());
                    return null;
                });
    }
}
