package vn.edu.iuh.keymech.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

final class ChatCircuitBreaker {
    private final int failureLimit;
    private final Duration cooldown;
    private final Clock clock;
    private Instant retryAt;
    private boolean probeRunning;
    private int failures;
    private long generation;

    ChatCircuitBreaker(int failureLimit, Duration cooldown, Clock clock) {
        this.failureLimit = failureLimit;
        this.cooldown = cooldown;
        this.clock = clock;
    }

    synchronized Attempt acquire() {
        if (retryAt == null) return new Attempt(generation, false);
        if (probeRunning || clock.instant().isBefore(retryAt)) return null;
        probeRunning = true;
        return new Attempt(generation, true);
    }

    synchronized void complete(Attempt attempt, Outcome outcome) {
        if (attempt.generation() != generation) return;
        if (attempt.probe()) probeRunning = false;
        switch (outcome) {
            case SKIPPED -> { }
            case SUCCESS -> {
                failures = 0;
                retryAt = null;
            }
            case FAILURE -> {
                if (attempt.probe() || ++failures >= failureLimit) {
                    retryAt = clock.instant().plus(cooldown);
                    generation++;
                }
            }
        }
    }

    record Attempt(long generation, boolean probe) {}

    enum Outcome { SUCCESS, FAILURE, SKIPPED }
}
