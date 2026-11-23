package kz.samat.smarthealth.clinicservice.service;

import java.util.UUID;

import kz.samat.smarthealth.clinicservice.config.ServicesProperties;
import kz.samat.smarthealth.clinicservice.exception.ForbiddenException;
import kz.samat.smarthealth.clinicservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.clinicservice.model.dto.RoleRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-user-service directly, not through the gateway. Connection errors and 5xx responses are retried
 * with backoff, and a circuit breaker stops calling while the service keeps failing. Either way the caller
 * gets a 503.
 */
@Slf4j
@Component
public class UserClient {

    public static final String ADMIN_CANNOT_CREATE_CLINICS = "Administrators cannot create clinics";
    public static final String MINOR_CANNOT_CREATE_CLINICS = "Patients under 18 and dependents cannot create clinics";

    private static final String SERVICE_NAME = "user-service";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public UserClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                      CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.userService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    /** Safe to retry: giving a role the user has changes nothing. */
    public void makeClinicAdmin(UUID userId) {
        circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.post()
                        .uri("/internal/v1/users/{id}/roles", userId)
                        .body(new RoleRequest("CLINIC_ADMIN"))
                        .retrieve()
                        .toBodilessEntity()),
                failure -> {
                    // sh-user-service refuses to make an administrator a clinic admin, such as one whose token
                    // predates the role.
                    if (failure instanceof HttpClientErrorException.Conflict) {
                        throw new ForbiddenException(ADMIN_CANNOT_CREATE_CLINICS);
                    }
                    if (failure instanceof HttpClientErrorException.Forbidden) {
                        throw new ForbiddenException(MINOR_CANNOT_CREATE_CLINICS);
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("User service");
                });
    }
}
