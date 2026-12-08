package kz.samat.smarthealth.medicalrecordservice.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import kz.samat.smarthealth.medicalrecordservice.config.ServicesProperties;
import kz.samat.smarthealth.medicalrecordservice.exception.BadRequestException;
import kz.samat.smarthealth.medicalrecordservice.exception.ServiceUnavailableException;
import kz.samat.smarthealth.medicalrecordservice.model.dto.DocumentFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Calls sh-document-analyzer, which reads every page of a document with AI, so a call takes up to
 * services.document-analyzer-timeout rather than the usual five seconds. Connection errors and 5xx answers are
 * retried twice with backoff (1 s, 2 s): each attempt costs an AI call, so fewer than for other services. A circuit
 * breaker stops calling while the analyzer keeps failing.
 */
@Slf4j
@Component
public class DocumentAnalyzerClient {

    private static final String SERVICE_NAME = "document-analyzer";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;

    public DocumentAnalyzerClient(RestClient.Builder restClientBuilder, ServicesProperties services,
                                  CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(services.documentAnalyzerTimeout());
        this.restClient = restClientBuilder.clone()
                .baseUrl(services.documentAnalyzer())
                .requestFactory(requestFactory)
                .build();
        this.circuitBreaker = circuitBreakerFactory.create(SERVICE_NAME);
        this.retryTemplate = new RetryTemplate(RetryPolicy.builder()
                .maxRetries(2)
                .delay(Duration.ofSeconds(1))
                .multiplier(2)
                .includes(ResourceAccessException.class, HttpServerErrorException.class)
                .build());
    }

    /**
     * Sends the pages, in order, and returns the analysis as the JSON the analyzer answered with.
     *
     * @throws BadRequestException         when the analyzer cannot read the document, which another try won't change
     * @throws ServiceUnavailableException when the analyzer cannot be reached or keeps failing
     */
    public String analyze(List<DocumentFile> pages) {
        MultiValueMap<String, HttpEntity<ByteArrayResource>> body = new LinkedMultiValueMap<>();
        pages.forEach(page -> {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(page.contentType()));
            headers.setContentDisposition(ContentDisposition.formData()
                    .name("files")
                    .filename(page.fileName(), StandardCharsets.UTF_8)
                    .build());
            body.add("files", new HttpEntity<>(new ByteArrayResource(page.content()), headers));
        });
        long totalBytes = pages.stream().mapToLong(page -> page.content().length).sum();
        AtomicInteger attempts = new AtomicInteger();
        long started = System.nanoTime();
        return circuitBreaker.run(
                () -> retryTemplate.invoke(() -> {
                    int attempt = attempts.incrementAndGet();
                    long attemptStarted = System.nanoTime();
                    log.debug("Sending {} pages, {} bytes, to {}, attempt {}", pages.size(), totalBytes, SERVICE_NAME,
                            attempt);
                    try {
                        String analysis = restClient.post()
                                .uri("/api/v1/analyses")
                                .contentType(MediaType.MULTIPART_FORM_DATA)
                                .body(body)
                                .retrieve()
                                .body(String.class);
                        log.info("{} analyzed {} pages, {} bytes, in {} ms on attempt {}", SERVICE_NAME, pages.size(),
                                totalBytes, elapsedMillis(attemptStarted), attempt);
                        return analysis;
                    } catch (ResourceAccessException | HttpServerErrorException e) {
                        // Retried with backoff until the attempts run out.
                        log.warn("Attempt {} to reach {} failed after {} ms: {}", attempt, SERVICE_NAME,
                                elapsedMillis(attemptStarted), e.toString());
                        throw e;
                    }
                }),
                failure -> {
                    if (failure instanceof HttpClientErrorException clientError) {
                        log.warn("{} refused the document of {} pages with {}: {}", SERVICE_NAME, pages.size(),
                                clientError.getStatusCode(), clientError.getResponseBodyAsString());
                        throw new BadRequestException("The document could not be analyzed");
                    }
                    // No attempts means the circuit breaker is open and did not call the analyzer at all.
                    log.warn("Call to {} failed after {} attempts and {} ms: {}", SERVICE_NAME, attempts.get(),
                            elapsedMillis(started), failure.toString());
                    throw new ServiceUnavailableException("Document analyzer");
                });
    }

    private static long elapsedMillis(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
