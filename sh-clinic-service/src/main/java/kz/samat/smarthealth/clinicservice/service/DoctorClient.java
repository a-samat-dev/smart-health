package kz.samat.smarthealth.clinicservice.service;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    /**
     * The doctors with these ids, whatever their status, by id, for showing their names and specializations.
     * Best effort: while sh-doctor-service cannot be reached the map is empty, and the names show as unknown.
     */
    public Map<UUID, DoctorDto> getDoctors(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> Arrays.stream(restClient.get()
                                .uri(uri -> uri.path("/internal/v1/doctors").queryParam("ids", ids.toArray()).build())
                                .retrieve()
                                .body(DoctorDto[].class))
                        .collect(Collectors.toMap(DoctorDto::userId, Function.identity()))),
                failure -> {
                    log.warn("Could not look up doctors' names in {}: {}", SERVICE_NAME, failure.toString());
                    return Map.of();
                });
    }

    /** The doctor's name, or null while sh-doctor-service cannot be reached. */
    public String getName(UUID doctorId) {
        DoctorDto doctor = getDoctors(List.of(doctorId)).get(doctorId);
        return doctor == null ? null : doctor.fullName();
    }
}
