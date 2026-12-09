package kz.samat.smarthealth.appointmentservice.service;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import kz.samat.smarthealth.appointmentservice.config.ServicesProperties;
import kz.samat.smarthealth.appointmentservice.exception.BadRequestException;
import kz.samat.smarthealth.appointmentservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.appointmentservice.model.dto.ClinicDto;
import kz.samat.smarthealth.appointmentservice.model.dto.ClinicScheduleDto;
import kz.samat.smarthealth.appointmentservice.model.dto.Schedule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-clinic-service directly, not through the gateway, with retries and a circuit breaker like
 * {@link DoctorClient}.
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

    /** The doctor's hours at an active clinic they work at; otherwise a 400 for the caller. */
    public Schedule getSchedule(UUID clinicId, UUID doctorId) {
        ClinicScheduleDto schedule = circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.get()
                        .uri("/internal/v1/clinics/{clinicId}/doctors/{doctorId}", clinicId, doctorId)
                        .retrieve()
                        .body(ClinicScheduleDto.class)),
                failure -> {
                    if (failure instanceof HttpClientErrorException.NotFound) {
                        throw new BadRequestException("The doctor does not work at clinic " + clinicId);
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("Clinic service");
                });
        if (!schedule.isActive()) {
            throw new BadRequestException(schedule.clinicName() + " is not taking appointments");
        }
        return schedule.schedule();
    }

    /**
     * The clinics with these ids, whatever their status, by id, for showing their names. Best effort: while
     * sh-clinic-service cannot be reached the map is empty, and the names show as unknown.
     */
    public Map<UUID, ClinicDto> getClinics(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> Arrays.stream(restClient.get()
                                .uri(uri -> uri.path("/internal/v1/clinics").queryParam("ids", ids.toArray()).build())
                                .retrieve()
                                .body(ClinicDto[].class))
                        .collect(Collectors.toMap(ClinicDto::id, Function.identity()))),
                failure -> {
                    log.warn("Could not look up clinics' names in {}: {}", SERVICE_NAME, failure.toString());
                    return Map.of();
                });
    }
}
