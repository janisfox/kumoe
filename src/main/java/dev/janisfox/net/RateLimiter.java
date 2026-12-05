package dev.janisfox.net;

import java.time.Duration;
import java.util.ArrayDeque;

/**
 * Sliding-window limiter: at most {@code limit} requests per {@code window}. Instead of rejecting,
 * {@link #reserve()} books the next free slot and says how long to wait for it.
 */
public final class RateLimiter {
	private final int limit;
	private final long windowMs;
	private final ArrayDeque<Long> slots = new ArrayDeque<>();
	private long blockedUntil;

	public RateLimiter(int limit, Duration window) {
		if (limit <= 0) throw new IllegalArgumentException("limit must be positive");
		this.limit = limit;
		this.windowMs = window.toMillis();
	}

	/** Reserves a slot and returns the milliseconds to wait before using it (0 = go now). */
	public synchronized long reserve() {
		long now = System.currentTimeMillis();
		while (!slots.isEmpty() && slots.peekFirst() <= now - windowMs) slots.pollFirst();
		long at = Math.max(now, blockedUntil);
		if (slots.size() >= limit) {
			// Oldest booked slot inside the window frees up after windowMs.
			Long[] booked = slots.toArray(Long[]::new);
			at = Math.max(at, booked[slots.size() - limit] + windowMs);
		}
		slots.addLast(at);
		return at - now;
	}

	/** Pauses all requests until {@code epochMs}, e.g. after a 429 with {@code Retry-After}. */
	public synchronized void blockUntil(long epochMs) {
		blockedUntil = Math.max(blockedUntil, epochMs);
	}
}
