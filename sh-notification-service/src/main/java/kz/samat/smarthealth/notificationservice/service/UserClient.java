package kz.samat.smarthealth.notificationservice.service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.config.ServicesProperties;
import kz.samat.smarthealth.notificationservice.model.dto.UserDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-user-service's internal endpoints directly, not through the gateway, with the same retries and
 * circuit breaker as {@link AppointmentClient}. A notification is never lost over what it cannot say: when
 * sh-user-service cannot answer, these fall back to defaults.
 */
@Slf4j
@Component
public class UserClient {

    private static final String SERVICE_NAME = "user-service";
    private static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("ru");

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public UserClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                      CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.userService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    /** The language the user reads their notifications in; Russian, the default, when sh-user-service cannot say. */
    public Locale getLocale(UUID userId) {
        return getUser(userId).map(UserDto::locale).orElse(DEFAULT_LOCALE);
    }

    /** The user, or empty when sh-user-service cannot say. */
    public Optional<UserDto> getUser(UUID userId) {
        return circuitBreaker.run(
                () -> Optional.ofNullable(retryTemplate.invoke(() -> restClient.get()
                        .uri("/internal/v1/users/{id}", userId)
                        .retrieve()
                        .body(UserDto.class))),
                failure -> {
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    return Optional.empty();
                });
    }

    /**
     * The dependent's guardians, who get a copy of their medical record notifications. None when sh-user-service
     * cannot say: the dependent's own notification still goes out.
     */
    public List<UserDto> getGuardians(UUID dependentId) {
        return circuitBreaker.run(
                () -> {
                    UserDto[] guardians = retryTemplate.invoke(() -> restClient.get()
                            .uri("/internal/v1/users/{id}/guardians", dependentId)
                            .retrieve()
                            .body(UserDto[].class));
                    return guardians == null ? List.<UserDto>of() : Arrays.asList(guardians);
                },
                failure -> {
                    log.warn("Call to {} failed, no guardian gets a copy: {}", SERVICE_NAME, failure.toString());
                    return List.of();
                });
    }
}
