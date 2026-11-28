package com.schoolmanagement.ai;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * At most {@value #PER_SCHOOL} AI requests running at once for one school (owner, 2026-11-28). Each request waits
 * for the AI's answer for up to the timeout, holding a server thread; without this, a whole school asking at once
 * before an exam could slow the app for everyone. One more than that is told to try again in a minute.
 */
@Component
public class AiConcurrencyGate {

    public static final int PER_SCHOOL = 10;

    private final Map<Long, Semaphore> schools = new ConcurrentHashMap<>();

    /** True when the request may go ahead; it must then call {@link #leave(Long)} when done. */
    public boolean tryEnter(Long schoolId) {
        return semaphore(schoolId).tryAcquire();
    }

    public void leave(Long schoolId) {
        semaphore(schoolId).release();
    }

    private Semaphore semaphore(Long schoolId) {
        return schools.computeIfAbsent(schoolId, id -> new Semaphore(PER_SCHOOL));
    }
}
