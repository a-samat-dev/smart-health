package kz.samat.smarthealth.notificationservice.service;

import java.util.Locale;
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
 * circuit breaker as {@link AppointmentClient}.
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

    /**
     * The language the user reads their notifications in. Russian, the default, when sh-user-service cannot say, so a
     * notification is never lost over its language.
     */
    public Locale getLocale(UUID userId) {
        return circuitBreaker.run(
                () -> {
                    UserDto user = retryTemplate.invoke(() -> restClient.get()
                            .uri("/internal/v1/users/{id}", userId)
                            .retrieve()
                            .body(UserDto.class));
                    return user == null || user.language() == null ? DEFAULT_LOCALE : Locale.forLanguageTag(user.language());
                },
                failure -> {
                    log.warn("Call to {} failed, writing in Russian: {}", SERVICE_NAME, failure.toString());
                    return DEFAULT_LOCALE;
                });
    }
}
