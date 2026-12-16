package com.cs7530.ChatApp.limit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** Tests the counting with a fake clock, so we don't have to wait. */
class RateLimiterTest {

	private Instant now = Instant.parse("2026-12-16T10:00:00Z");
	private final RateLimiter limiter = new RateLimiter(2, Duration.ofSeconds(10), () -> now);

	@Test
	void stopsAtTheLimitAndAllowsAgainAfterTheWindow() {
		assertThat(limiter.tryUse("alice")).isTrue();
		assertThat(limiter.tryUse("alice")).isTrue();
		assertThat(limiter.tryUse("alice")).isFalse();

		now = now.plusSeconds(9);
		assertThat(limiter.tryUse("alice")).isFalse();

		now = now.plusSeconds(1); // 10 seconds after the first use
		assertThat(limiter.tryUse("alice")).isTrue();
	}

	@Test
	void eachKeyIsCountedAlone() {
		limiter.tryUse("alice");
		limiter.tryUse("alice");
		assertThat(limiter.tryUse("alice")).isFalse();
		assertThat(limiter.tryUse("bob")).isTrue();
	}

	@Test
	void resetStartsFromZero() {
		limiter.tryUse("alice");
		limiter.tryUse("alice");
		limiter.reset("alice");
		assertThat(limiter.tryUse("alice")).isTrue();
	}
}
