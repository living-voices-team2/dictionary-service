package com.livingvoices.dictionaryservice.entry;

import java.net.http.HttpClient;
import java.time.Duration;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class RecordingAccess {

    private static final Logger log = LoggerFactory.getLogger(RecordingAccess.class);
    private final RestClient client;
    private final CircuitBreaker breaker;
    private final Retry retry;

    RecordingAccess(RestClient.Builder builder,
                    @Value("${recording.base-url}") String baseUrl,
                    @Value("${recording.connect-timeout:1s}") Duration connectTimeout,
                    @Value("${recording.read-timeout:2s}") Duration readTimeout,
                    @Value("${recording.retry-delay:100ms}") Duration retryDelay,
                    @Value("${recording.open-duration:15s}") Duration openDuration) {
        var http = HttpClient.newBuilder().connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(readTimeout);
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
        retry = Retry.of("recording", RetryConfig.custom().maxAttempts(3)
                .intervalFunction(IntervalFunction.ofExponentialBackoff(retryDelay, 2.0))
                .retryExceptions(HttpServerErrorException.class, ResourceAccessException.class).build());
        breaker = CircuitBreaker.of("recording", CircuitBreakerConfig.custom()
                .slidingWindowSize(10).minimumNumberOfCalls(5).failureRateThreshold(50)
                .waitDurationInOpenState(openDuration).permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(HttpClientErrorException.class).build());

        breaker.getEventPublisher().onStateTransition(event ->
                log.info("Recording circuit breaker state transition: {}",
                        event.getStateTransition()));
    }

    boolean permits(long recordingId, String token) {
        try {
            return retry.executeSupplier(() -> breaker.executeSupplier(() ->
                    client.get().uri("/recordings/{id}", recordingId)
                            .headers(headers -> headers.setBearerAuth(token))
                            .retrieve().toBodilessEntity().getStatusCode().value() == 200));
        } catch (RestClientException | CallNotPermittedException unavailableOrDenied) {
            return false;
        }
    }
}
