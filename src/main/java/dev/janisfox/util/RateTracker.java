package dev.janisfox.util;

import java.time.Duration;

/**
 * Rolling per-hour rate of a cumulative counter (coins, XP, powder, items). Time only counts while the counter is
 * moving: after {@code idleTimeout} without a change the tracker pauses, so a break does not drag the rate down.
 * Allocation-free except {@link #elapsed()}; call from the client thread only.
 *
 * <pre>{@code
 * RateTracker coins = new RateTracker(Duration.ofSeconds(90));
 *
 * coins.add(1500);               // event based: you earned 1,500
 * coins.update(purseNow);        // or value based: feed the current total, deltas are derived
 *
 * hudLine = TextUtil.formatCoinsShort(coins.perHour()) + "/h";
 * if (resetPressed) coins.reset();
 * }</pre>
 */
public final class RateTracker {
	/** Rates are computed over at least this long, so the first sample does not show an absurd spike. */
	private static final long MIN_ELAPSED_NANOS = 10_000_000_000L;

	private final long idleNanos;
	private double total;
	private long activeNanos;
	private long lastEvent;
	private boolean started;
	private double lastValue;
	private boolean hasValue;

	/** Tracker with a 60 second idle timeout. */
	public RateTracker() {
		this(Duration.ofSeconds(60));
	}

	/** @param idleTimeout how long without {@code add}/{@code update} changes before time stops counting */
	public RateTracker(Duration idleTimeout) {
		this.idleNanos = idleTimeout.toNanos();
	}

	/** Records a gain of {@code amount} (ignored when not positive). */
	public void add(double amount) {
		if (amount <= 0) return;
		long now = System.nanoTime();
		if (started) activeNanos += Math.min(now - lastEvent, idleNanos);
		started = true;
		lastEvent = now;
		total += amount;
	}

	/**
	 * Feeds the current value of a cumulative counter (e.g. the purse). The first call only sets the baseline;
	 * later increases are added, decreases (spending) just move the baseline.
	 */
	public void update(double currentValue) {
		if (hasValue && currentValue > lastValue) add(currentValue - lastValue);
		lastValue = currentValue;
		hasValue = true;
	}

	/** Sum of everything added since the last {@link #reset()}. */
	public double total() {
		return total;
	}

	/** Active time (idle stretches excluded). */
	public Duration elapsed() {
		return Duration.ofNanos(elapsedNanos());
	}

	/** Gain per hour over the active time, or 0 before anything was added. */
	public double perHour() {
		if (!started) return 0;
		return total * 3_600_000_000_000.0 / Math.max(elapsedNanos(), MIN_ELAPSED_NANOS);
	}

	/** True once something was added and the idle timeout has passed since the last gain. */
	public boolean isPaused() {
		return started && System.nanoTime() - lastEvent > idleNanos;
	}

	public boolean isStarted() {
		return started;
	}

	/** Clears total and time. The {@link #update} baseline is kept so spending/gaining continues to work. */
	public void reset() {
		total = 0;
		activeNanos = 0;
		started = false;
	}

	private long elapsedNanos() {
		if (!started) return 0;
		return activeNanos + Math.min(System.nanoTime() - lastEvent, idleNanos);
	}
}
