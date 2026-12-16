package com.cs7530.ChatApp.limit;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts how often someone does something, and says "no" when it's too often.
 *
 * Example: new RateLimiter(10, Duration.ofSeconds(10), clock) allows 10 uses per 10 seconds for each key.
 * The key says WHO we are counting, for example a username or an internet address.
 *
 * The counts are kept in memory, so they start again when the app restarts.
 * With more than one server, each server would count on its own.
 */
public class RateLimiter {

	/** How many times a key was used, and when its counting started. */
	private record Counter(int uses, Instant start) {
	}

	private final int maxUses;
	private final Duration window;
	private final InstantSource clock; // gives the current time; tests use a fake one

	private final Map<String, Counter> counters = new ConcurrentHashMap<>();
	private volatile Instant lastCleanup;

	public RateLimiter(int maxUses, Duration window, InstantSource clock) {
		this.maxUses = maxUses;
		this.window = window;
		this.clock = clock;
		this.lastCleanup = clock.instant();
	}

	/** Count one use. Returns true if it's allowed, false if this key has reached its limit. */
	public boolean tryUse(String key) {
		Instant now = clock.instant();
		removeOldCounters(now);

		// compute() changes one key as ONE step, so many requests at the same moment are all counted.
		Counter counter = counters.compute(key, (k, old) -> {
			if (old == null || isOver(old, now)) {
				return new Counter(1, now); // first use, or the time is over: start counting again
			}
			// Stop counting just above the limit, so the number can't grow forever.
			return new Counter(Math.min(old.uses() + 1, maxUses + 1), old.start());
		});
		return counter.uses() <= maxUses;
	}

	/** Forget this key, so it starts from zero again. */
	public void reset(String key) {
		counters.remove(key);
	}

	private boolean isOver(Counter counter, Instant now) {
		return !now.isBefore(counter.start().plus(window));
	}

	/** Once per window, remove counters that are no longer needed, so they don't fill up the memory. */
	private void removeOldCounters(Instant now) {
		if (now.isBefore(lastCleanup.plus(window))) {
			return;
		}
		lastCleanup = now;
		counters.values().removeIf(counter -> isOver(counter, now));
	}
}
