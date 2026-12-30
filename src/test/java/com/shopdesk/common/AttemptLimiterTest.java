package com.shopdesk.common;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptLimiterTest {

    final AttemptLimiter limiter = new AttemptLimiter(2, Duration.ofMinutes(15));
    final Instant start = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void blocksOnlyTheKeyThatUsedAllItsAttempts() {
        assertThat(limiter.tryAcquire("a", start)).isTrue();
        assertThat(limiter.tryAcquire("a", start)).isTrue();
        assertThat(limiter.tryAcquire("a", start)).isFalse();

        assertThat(limiter.tryAcquire("b", start)).isTrue();
    }

    @Test
    void allowsAgainWhenTheWindowEnds() {
        limiter.tryAcquire("a", start);
        limiter.tryAcquire("a", start);

        assertThat(limiter.tryAcquire("a", start.plus(Duration.ofMinutes(14)))).isFalse();
        assertThat(limiter.tryAcquire("a", start.plus(Duration.ofMinutes(15)))).isTrue();
    }

    @Test
    void releasedAttemptCanBeUsedAgain() {
        limiter.tryAcquire("a", start);
        limiter.tryAcquire("a", start);
        limiter.release("a");

        assertThat(limiter.tryAcquire("a", start)).isTrue();
        assertThat(limiter.tryAcquire("a", start)).isFalse();
    }
}
