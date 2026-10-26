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
    /**
     * The webhook: refused calls (a missing or wrong signature, an unknown
     * school) per address, a minute; past it they get 429. A correctly signed
     * call is never counted nor refused, so junk cannot crowd out Razorpay's
     * real ones (review pass 2, finding 3).
     */
    public static final int WEBHOOK_REFUSED_PER_MINUTE = 30;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    /** Daily caps, kept apart from the minute windows (before-launch list, items 6 and 10). */
    private final Map<String, Window> days = new ConcurrentHashMap<>();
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

    /**
     * True when this key has already reached {@code limit} this minute. Counts
     * nothing: for limits on failures, checked before the work and counted
     * with {@link #recordFailure} only when it fails.
     */
    public boolean exceeded(String bucket, String key, int limit) {
        Window window = windows.get(bucket + "|" + key);
        return window != null && window.minute == clock.millis() / 60_000 && window.count.get() >= limit;
    }

    /** Counts one failure against {@code key} this minute. */
    public void recordFailure(String bucket, String key) {
        allow(bucket, key, Integer.MAX_VALUE);
    }

    /**
     * As {@link #allow}, over a day instead of a minute: for daily caps on
     * top of a per-minute limit. The day runs midnight to midnight UTC
     * (5:30 am in India). In memory, so a restart starts a fresh day.
     */
    public boolean allowToday(String bucket, String key, int limit) {
        long day = clock.millis() / 86_400_000;
        Window window = days.compute(bucket + "|" + key,
                (k, w) -> w == null || w.minute != day ? new Window(day) : w);
        if (days.size() > 50_000) {
            days.entrySet().removeIf(e -> e.getValue().minute != day);
        }
        return window.count.incrementAndGet() <= limit;
    }

    private static final class Window {
        /** The minute, or for a daily cap the day, this window counts. */
        private final long minute;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long minute) {
            this.minute = minute;
        }
    }
}
