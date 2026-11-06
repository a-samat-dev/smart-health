package kz.samat.smarthealth.doctorservice.service;

import kz.samat.smarthealth.doctorservice.config.ServicesProperties;
import kz.samat.smarthealth.doctorservice.model.dto.NotificationRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Sends notifications to sh-notification-service, with retries and a circuit breaker. Best effort: a
 * notification that cannot be sent is logged, and what caused it still happens.
 */
@Slf4j
@Component
public class NotificationClient {

    private static final String SERVICE_NAME = "notification-service";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public NotificationClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                              CircuitBreakerFactory<?, ?> circuitBreakerFactory, RetryTemplate retryTemplate) {
        this.restClient = restClientBuilder.baseUrl(services.notificationService()).build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = retryTemplate;
    }

    public void notify(NotificationRequest notification) {
        circuitBreaker.run(
                () -> retryTemplate.invoke(() -> restClient.post()
                        .uri("/internal/v1/notifications")
                        .body(notification)
                        .retrieve()
                        .toBodilessEntity()),
                failure -> {
                    log.warn("Could not notify user {} ({}): {}", notification.userId(), notification.type(), failure.toString());
                    return null;
                });
    }
}
