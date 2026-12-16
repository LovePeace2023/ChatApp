package com.cs7530.ChatApp.limit;

import java.time.Duration;
import java.time.InstantSource;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** All the limits in one place. Change the numbers in application.properties. */
@Component
@EnableConfigurationProperties(LimitProperties.class)
public class RateLimits {

	/** Login attempts for one username from one internet address. Stops guessing one person's password. */
	public final RateLimiter loginPerUser;

	/** All login attempts from one internet address. Stops trying one password on many usernames. */
	public final RateLimiter loginPerAddress;

	public final RateLimiter registerPerAddress;
	public final RateLimiter roomsPerUser;
	public final RateLimiter messagesPerUser;

	public RateLimits(LimitProperties limits) {
		InstantSource clock = InstantSource.system();
		loginPerUser = new RateLimiter(limits.loginPerUser(), Duration.ofMinutes(15), clock);
		loginPerAddress = new RateLimiter(limits.loginPerAddress(), Duration.ofMinutes(15), clock);
		registerPerAddress = new RateLimiter(limits.registerPerAddress(), Duration.ofHours(1), clock);
		roomsPerUser = new RateLimiter(limits.roomsPerUser(), Duration.ofHours(1), clock);
		messagesPerUser = new RateLimiter(limits.messagesPerUser(), Duration.ofSeconds(10), clock);
	}
}
