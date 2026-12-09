package kz.samat.smarthealth.feedbackservice.service;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import kz.samat.smarthealth.feedbackservice.config.ServicesProperties;
import kz.samat.smarthealth.feedbackservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.feedbackservice.exception.UserNotFoundException;
import kz.samat.smarthealth.feedbackservice.model.dto.UserDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-user-service's internal endpoints directly, not through the gateway, with the same retries and
 * circuit breaker as {@link DoctorClient}.
 */
@Slf4j
@Component
public class UserClient {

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

    public UserDto getUser(UUID id) {
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.get()
                        .uri("/internal/v1/users/{id}", id)
                        .retrieve()
                        .body(UserDto.class)),
                failure -> {
                    if (failure instanceof HttpClientErrorException.NotFound) {
                        throw new UserNotFoundException(id);
                    }
                    log.warn("Call to {} failed: {}", SERVICE_NAME, failure.toString());
                    throw new ServiceUnavailableException("User service");
                });
    }

    /**
     * The users with these ids, by id, for showing their names. Best effort: while the service cannot be reached
     * the map is empty, and the names show as unknown.
     */
    public Map<UUID, UserDto> getUsers(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> Arrays.stream(restClient.get()
                                .uri(uri -> uri.path("/internal/v1/users").queryParam("ids", ids.toArray()).build())
                                .retrieve()
                                .body(UserDto[].class))
                        .collect(Collectors.toMap(UserDto::id, Function.identity()))),
                failure -> {
                    log.warn("Could not look up users' names in {}: {}", SERVICE_NAME, failure.toString());
                    return Map.of();
                });
    }
}
