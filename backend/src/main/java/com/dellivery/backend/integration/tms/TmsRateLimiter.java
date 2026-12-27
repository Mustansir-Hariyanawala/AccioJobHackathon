
package com.dellivery.backend.integration.tms;

import com.dellivery.backend.config.TmsProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.TimeUnit;

@Component
public class TmsRateLimiter {

    private static final int TMS_HARD_LIMIT = 30;

    private static final long WINDOW_NANOS =
            TimeUnit.MINUTES.toNanos(1);

    private final Deque<Long> requestTimes = new ArrayDeque<>();

    private final int maxRequests;

    public TmsRateLimiter(TmsProperties properties) {

        int configuredLimit = properties.getRequestsPerMinute();

        if (configuredLimit < 1) {
            throw new IllegalArgumentException(
                    "TMS rate limit must be at least 1"
            );
        }

        this.maxRequests = Math.min(
                configuredLimit,
                TMS_HARD_LIMIT
        );
    }

    public synchronized void acquire() {

        while (true) {

            long now = System.nanoTime();

            // Remove requests outside the 60-second window.
            while (!requestTimes.isEmpty()
                    && now - requestTimes.peekFirst() >= WINDOW_NANOS) {

                requestTimes.removeFirst();
            }

            // Capacity available.
            if (requestTimes.size() < maxRequests) {

                requestTimes.addLast(now);

                return;
            }

            // Calculate time until the oldest request expires.
            long oldestRequest = requestTimes.peekFirst();

            long waitNanos =
                    WINDOW_NANOS - (now - oldestRequest);

            sleep(waitNanos);
        }
    }

    private void sleep(long nanos) {

        try {

            long millis = TimeUnit.NANOSECONDS.toMillis(nanos);

            int remainingNanos = (int) (
                    nanos - TimeUnit.MILLISECONDS.toNanos(millis)
            );

            Thread.sleep(millis, remainingNanos);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Interrupted while waiting for TMS rate limiter",
                    exception
            );
        }
    }
}
