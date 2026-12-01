package com.codelens.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.codelens.common.error.RateLimitExceededException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    private final RateLimiter limiter = new RateLimiter(clock);

    @Test
    void allowsRequestsUpToTheLimitThenRejects() {
        limiter.acquire("user", 2, WINDOW, "slow down");
        limiter.acquire("user", 2, WINDOW, "slow down");

        RateLimitExceededException ex = catchThrowableOfType(
                RateLimitExceededException.class, () -> limiter.acquire("user", 2, WINDOW, "slow down"));

        assertThat(ex).hasMessage("slow down");
        assertThat(ex.getRetryAfter()).isEqualTo(WINDOW);
    }

    @Test
    void windowSlidesSoOldRequestsStopCounting() {
        limiter.acquire("user", 1, WINDOW, "slow down");
        clock.advance(Duration.ofSeconds(61));

        assertThatCode(() -> limiter.acquire("user", 1, WINDOW, "slow down")).doesNotThrowAnyException();
    }

    @Test
    void keysAreIndependent() {
        limiter.acquire("alice", 1, WINDOW, "slow down");

        assertThatCode(() -> limiter.acquire("bob", 1, WINDOW, "slow down")).doesNotThrowAnyException();
    }

    @Test
    void resetClearsTheHistory() {
        limiter.acquire("user", 1, WINDOW, "slow down");
        limiter.reset("user");

        assertThatCode(() -> limiter.acquire("user", 1, WINDOW, "slow down")).doesNotThrowAnyException();
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
