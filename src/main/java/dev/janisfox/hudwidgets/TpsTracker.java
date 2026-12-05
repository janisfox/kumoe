package dev.janisfox.hudwidgets;

/**
 * Estimates the server TPS from the interval between world time packets: the game time advances by the number of
 * server ticks that passed, so {@code ticks / seconds} between two packets is the tick rate. Only an estimate: network
 * jitter shows up as noise (hence the average over the last few samples) and a server that sends time updates rarely
 * gives a coarse value.
 */
public final class TpsTracker {
	private static final int SAMPLES = 8;
	private static final double[] ring = new double[SAMPLES];
	private static int count;
	private static int next;
	private static long lastGameTime = Long.MIN_VALUE;
	private static long lastNanos;
	private static double average = Double.NaN;

	private TpsTracker() {}

	/** Called from the client thread for every {@code ClientboundSetTimePacket}. */
	public static void onTimePacket(long gameTime) {
		long now = System.nanoTime();
		if (lastGameTime != Long.MIN_VALUE) {
			double seconds = (now - lastNanos) / 1e9;
			long ticks = gameTime - lastGameTime;
			if (seconds > 0.25 && seconds < 15 && ticks >= 0) {
				ring[next] = Math.min(20.0, ticks / seconds);
				next = (next + 1) % SAMPLES;
				count = Math.min(count + 1, SAMPLES);
				double sum = 0;
				for (int i = 0; i < count; i++) sum += ring[i];
				average = sum / count;
			} else {
				reset(); // world change, lag spike or time jump: start over
			}
		}
		lastGameTime = gameTime;
		lastNanos = now;
	}

	/** Estimated TPS (0-20), or NaN while there are no samples or the last packet is older than 15 seconds. */
	public static double tps() {
		if (lastGameTime == Long.MIN_VALUE || (System.nanoTime() - lastNanos) / 1e9 > 15) return Double.NaN;
		return average;
	}

	private static void reset() {
		count = 0;
		next = 0;
		average = Double.NaN;
	}
}
