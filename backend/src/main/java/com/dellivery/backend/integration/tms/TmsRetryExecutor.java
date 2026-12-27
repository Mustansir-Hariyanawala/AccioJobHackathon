
package com.dellivery.backend.integration.tms;

import com.dellivery.backend.config.TmsProperties;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Component
public class TmsRetryExecutor {

    private static final long BASE_DELAY_MS = 500;

    private static final long MAX_BACKOFF_MS = 10_000;

    private final TmsProperties properties;

    private final TmsRateLimiter rateLimiter;

    public TmsRetryExecutor(
            TmsProperties properties,
            TmsRateLimiter rateLimiter
    ) {
        this.properties = properties;
        this.rateLimiter = rateLimiter;
    }

    public <T> T execute(
            String operation,
            Supplier<T> request
    ) {

        int maxAttempts = Math.max(
                1,
                properties.getMaxAttempts()
        );

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {

            // Every HTTP attempt, including retries,
            // must pass through the rate limiter.
            rateLimiter.acquire();

            try {

                return request.get();

            } catch (HttpStatusCodeException exception) {

                int statusCode =
                        exception.getStatusCode().value();

                boolean retryable =
                        statusCode == 429 || statusCode >= 500;

                if (!retryable || attempt == maxAttempts) {

                    throw new TmsApiException(
                            operation,
                            statusCode,
                            exception
                    );
                }

                long delay = statusCode == 429
                        ? getRetryAfter(exception.getResponseHeaders())
                        : getBackoffDelay(attempt);

                sleep(delay);

            } catch (ResourceAccessException exception) {

                if (attempt == maxAttempts) {

                    throw new TmsApiException(
                            operation,
                            -1,
                            exception
                    );
                }

                sleep(getBackoffDelay(attempt));
            }
        }

        throw new TmsApiException(
                operation,
                -1,
                new IllegalStateException("Unexpected retry termination")
        );
    }

    private long getBackoffDelay(int attempt) {

        long exponential = Math.min(
                MAX_BACKOFF_MS,
                BASE_DELAY_MS * (1L << Math.min(attempt - 1, 10))
        );

        long jitter = ThreadLocalRandom.current()
                .nextLong(0, 251);

        return exponential + jitter;
    }

    private long getRetryAfter(HttpHeaders headers) {

        if (headers == null) {
            return BASE_DELAY_MS;
        }

        String retryAfter = headers.getFirst("Retry-After");

        if (retryAfter == null || retryAfter.isBlank()) {
            return BASE_DELAY_MS;
        }

        // Retry-After may contain a delay in seconds.
        try {

            return Math.max(
                    0,
                    Math.multiplyExact(
                            Long.parseLong(retryAfter.trim()),
                            1000L
                    )
            );

        } catch (NumberFormatException ignored) {
            // Try parsing an HTTP date below.
        }

        // Retry-After may also contain an HTTP date.
        try {

            Instant retryTime = ZonedDateTime.parse(
                    retryAfter,
                    DateTimeFormatter.RFC_1123_DATE_TIME
            ).toInstant();

            return Math.max(
                    0,
                    Duration.between(
                            Instant.now(),
                            retryTime
                    ).toMillis()
            );

        } catch (Exception ignored) {

            return BASE_DELAY_MS;
        }
    }

    private void sleep(long milliseconds) {

        try {

            Thread.sleep(milliseconds);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Interrupted during TMS retry backoff",
                    exception
            );
        }
    }
}
