package vn.edu.iuh.keymech.ai;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static vn.edu.iuh.keymech.ai.ChatCircuitBreaker.Outcome.FAILURE;
import static vn.edu.iuh.keymech.ai.ChatCircuitBreaker.Outcome.SUCCESS;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ChatCircuitBreakerTest {
    @Test
    void opensAndAllowsOnlyOneProbeBeforeRecovering() {
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-11-29T12:00:00Z");
        when(clock.instant()).thenReturn(start);
        var breaker = new ChatCircuitBreaker(3, Duration.ofSeconds(30), clock);
        var olderCall = breaker.acquire();
        for (int i = 0; i < 3; i++) breaker.complete(breaker.acquire(), FAILURE);
        breaker.complete(olderCall, SUCCESS);
        assertNull(breaker.acquire());

        when(clock.instant()).thenReturn(start.plusSeconds(30));
        var probe = breaker.acquire();
        assertNotNull(probe);
        assertNull(breaker.acquire());
        breaker.complete(probe, FAILURE);
        assertNull(breaker.acquire());

        when(clock.instant()).thenReturn(start.plusSeconds(60));
        var recovery = breaker.acquire();
        assertNotNull(recovery);
        breaker.complete(recovery, SUCCESS);
        assertNotNull(breaker.acquire());
        assertNotNull(breaker.acquire());
    }
}
