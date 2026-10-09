package com.schoolmanagement.finance.online;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limits the public pay page and the webhook: at most {@code limit} calls a
 * minute for one key (a caller's address, or a school's webhook). A fixed
 * one-minute window, kept in memory: enough to blunt token guessing and a
 * flood, on one server. Behind a load balancer this is per instance.
 */
@Component
public class PublicRateLimiter {

    /** Opening the pay page or asking its status: per address, a minute. */
    public static final int PAGE_PER_MINUTE = 60;
    /** Starting a payment (creates a gateway link): per address, a minute. */
    public static final int START_PER_MINUTE = 10;
    /** The webhook: per school, a minute. Razorpay retries on a refusal. */
    public static final int WEBHOOK_PER_MINUTE = 300;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public PublicRateLimiter() {
        this(Clock.systemUTC());
    }

    PublicRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** True when this call is within the limit (and counts it). */
    public boolean allow(String bucket, String key, int limit) {
        long minute = clock.millis() / 60_000;
        Window window = windows.compute(bucket + "|" + key,
                (k, w) -> w == null || w.minute != minute ? new Window(minute) : w);
        if (windows.size() > 50_000) {
            windows.entrySet().removeIf(e -> e.getValue().minute != minute);
        }
        return window.count.incrementAndGet() <= limit;
    }

    private static final class Window {
        private final long minute;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long minute) {
            this.minute = minute;
        }
    }
}
