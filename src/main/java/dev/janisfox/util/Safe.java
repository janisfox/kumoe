package dev.janisfox.util;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.janisfox.Kumoe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

/**
 * Fail-soft wrappers for callbacks that run every tick, frame or tooltip. Fabric's event invokers don't catch, so a
 * single unexpected server string (a scoreboard line, a tab widget, an item's lore) would otherwise crash the game.
 * Errors are logged once per source with the stack trace; repeats from the same source are counted, not logged.
 *
 * <pre>{@code
 * Safe.endTick(mc -> ...);              // instead of ClientTickEvents.END_CLIENT_TICK.register(...)
 * Safe.tooltip((stack, ctx, flag, lines) -> ...);
 * Safe.run("hud widget " + id, () -> ...);
 * }</pre>
 */
public final class Safe {
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

	private Safe() {}

	/** Registers an end-of-tick handler that can't take the client down. */
	public static void endTick(ClientTickEvents.EndTick handler) {
		String source = "tick handler " + name(handler);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long t = Profiler.start();
			try {
				handler.onEndTick(mc);
			} catch (RuntimeException e) {
				report(source, e);
			}
			Profiler.end(source, t);
		});
	}

	/** Registers a start-of-tick handler that can't take the client down. */
	public static void startTick(ClientTickEvents.StartTick handler) {
		String source = "tick handler " + name(handler);
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			long t = Profiler.start();
			try {
				handler.onStartTick(mc);
			} catch (RuntimeException e) {
				report(source, e);
			}
			Profiler.end(source, t);
		});
	}

	/** Registers a tooltip callback that can't take the client down (lines added before the error stay). */
	public static void tooltip(ItemTooltipCallback callback) {
		String source = "tooltip " + name(callback);
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			long t = Profiler.start();
			try {
				callback.getTooltip(stack, context, flag, lines);
			} catch (RuntimeException e) {
				report(source, e);
			}
			Profiler.end(source, t);
		});
	}

	/** Runs {@code task}; an exception is reported under {@code source} and swallowed. Returns false if it threw. */
	public static boolean run(String source, Runnable task) {
		long t = Profiler.start();
		try {
			task.run();
			return true;
		} catch (RuntimeException e) {
			report(source, e);
			return false;
		} finally {
			Profiler.end(source, t);
		}
	}

	/** Logs {@code e} the first time {@code source} fails with this exception type. */
	public static void report(String source, Throwable e) {
		if (REPORTED.add(source + '|' + e.getClass().getName())) {
			Kumoe.LOGGER.error("{} failed; it keeps running, further errors of this kind are not logged", source, e);
		}
	}

	/** Declaring class of a lambda or the class of a handler object, e.g. {@code dev.janisfox.qol.Warnings}. */
	private static String name(Object handler) {
		String n = handler.getClass().getName();
		int lambda = n.indexOf("$$Lambda");
		return lambda >= 0 ? n.substring(0, lambda) : n;
	}
}
