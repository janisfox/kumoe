package dev.janisfox.render;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.entity.Entity;

/**
 * Client-side glow outline for entities, as a rule registry: any feature registers a predicate and a color, and the
 * core mixin ({@code EntityGlowMixin}) makes matching entities glow in that color. Information display only; nothing
 * is sent to the server.
 *
 * <pre>{@code
 * Glow.register(e -> e instanceof Zombie && isTarget(e), () -> 0xFF5555);
 * Glow.register(e -> marked.contains(e.getId()), e -> colorOf(e));
 * }</pre>
 *
 * <p>Rules are tested in registration order, the first match wins. Results are cached per entity for one client tick,
 * so predicates run at most once per entity and tick even though the game asks every frame; they must be cheap and
 * must not depend on anything that changes faster than a tick. Colors are RGB ({@code 0xRRGGBB}).
 */
public final class Glow {
	private static final int UNKNOWN = -2, NONE = -1;

	private record Rule(Predicate<Entity> matches, ToIntFunction<Entity> color) {}

	private static final List<Rule> RULES = new CopyOnWriteArrayList<>();
	private static final Int2IntOpenHashMap CACHE = new Int2IntOpenHashMap();
	private static boolean initialized;

	static {
		CACHE.defaultReturnValue(UNKNOWN);
	}

	private Glow() {}

	/** Clears the per-tick cache; called once from {@code KumoeClient}. Safe to call more than once. */
	public static void init() {
		if (initialized) return;
		initialized = true;
		ClientTickEvents.START_CLIENT_TICK.register(mc -> CACHE.clear());
	}

	/** Entities matching {@code matches} glow in the fixed color {@code color.getAsInt()} (RGB). */
	public static void register(Predicate<Entity> matches, IntSupplier color) {
		RULES.add(new Rule(matches, e -> color.getAsInt()));
	}

	/** Entities matching {@code matches} glow in the color {@code color} returns for them (RGB). */
	public static void register(Predicate<Entity> matches, ToIntFunction<Entity> color) {
		RULES.add(new Rule(matches, color));
	}

	/** Cheap pre-check for the mixin. */
	public static boolean any() {
		return !RULES.isEmpty();
	}

	/** True if a rule makes {@code entity} glow. */
	public static boolean glows(Entity entity) {
		return color(entity) >= 0;
	}

	/** Outline color (RGB) of {@code entity}, or -1 if no rule matches. */
	public static int color(Entity entity) {
		int id;
		try {
			id = entity.getId();
		} catch (IllegalStateException e) {
			// not in a world (e.g. the profile viewer's player model): never glows
			return NONE;
		}
		int cached = CACHE.get(id);
		if (cached != UNKNOWN) return cached;
		int result = NONE;
		for (Rule rule : RULES) {
			if (rule.matches.test(entity)) {
				result = rule.color.applyAsInt(entity) & 0xFFFFFF;
				break;
			}
		}
		CACHE.put(id, result);
		return result;
	}
}
