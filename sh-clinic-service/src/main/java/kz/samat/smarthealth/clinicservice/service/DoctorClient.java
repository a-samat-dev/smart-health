package kz.samat.smarthealth.clinicservice.service;

import java.util.UUID;

import kz.samat.smarthealth.clinicservice.config.ServicesProperties;
import kz.samat.smarthealth.clinicservice.exception.DoctorNotFoundException;
import kz.samat.smarthealth.clinicservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.clinicservice.model.dto.DoctorDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-doctor-service directly, not through the gateway, with retries and a circuit breaker like
 * {@link UserClient}. It asks as no one in particular, so a doctor awaiting approval or deactivated is not found.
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

    /** An active doctor's profile. */
    public DoctorDto getActiveDoctor(UUID doctorId) {
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.get()
                        .uri("/api/v1/doctors/{id}", doctorId)
                        .retrieve()
                        .body(DoctorDto.class)),
                failure -> {
                    if (failure instanceof HttpClientErrorException.NotFound) {
                        throw new DoctorNotFoundException(doctorId);
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("Doctor service");
                });
    }
}
