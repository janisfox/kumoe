package dev.janisfox.entity;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Finds SkyBlock mobs through their name tags. SkyBlock shows a mob's name, level and health on a separate armor stand
 * above it, so every {@value #SCAN_TICKS} ticks the stands whose name matches {@link #TAG} are linked to the nearest
 * living entity below them and exposed as {@link SkyBlockMob}s.
 *
 * <pre>{@code
 * MobDetector.onMobSpawn(mob -> { if (mob.starred()) ... });
 * for (SkyBlockMob mob : MobDetector.mobs()) { ... }
 * SkyBlockMob mob = MobDetector.of(entity);          // null if the entity is not a known mob
 * }</pre>
 *
 * Everything runs on the client thread. Only mobs whose tag has a health part ({@code 1,234/2,000❤} or
 * {@code 5.4M❤}) are detected; bosses and NPCs without it are not.
 */
public final class MobDetector {
	private static final int SCAN_TICKS = 5;

	// Examples: "[Lv25] ✯ Zombie 1,234/2,000❤", "✯ Lost Adventurer 5.4M❤", "[Lv100] Revenant Horror 12.3M/15M❤",
	// "[Lv30] ♨ Corrupted Zombie 100/100❤" (the corruption symbol is a guess, "Corrupted" in the name also counts).
	private static final Pattern TAG = Pattern.compile(
		"^(?:\\[Lv(\\d+)\\]\\s*)?([✯♨☠]\\s*)*(.+?)\\s+([\\d,.]+[kKmMbB]?)(?:/([\\d,.]+[kKmMbB]?))?❤$");

	private static final Map<Integer, SkyBlockMob> MOBS = new HashMap<>();
	private static final List<Consumer<SkyBlockMob>> SPAWN = new CopyOnWriteArrayList<>();
	private static final List<Consumer<SkyBlockMob>> DESPAWN = new CopyOnWriteArrayList<>();
	private static int ticks;

	private MobDetector() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < SCAN_TICKS) return;
			ticks = 0;
			try {
				scan(mc);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Mob scan failed", e);
			}
		});
	}

	// ---------------------------------------------------------------- queries

	/** Every mob currently known (a live view of a copy; safe to iterate while mobs come and go). */
	public static Collection<SkyBlockMob> mobs() {
		return List.copyOf(MOBS.values());
	}

	/** The mob for {@code entity}, or null. */
	public static SkyBlockMob of(Entity entity) {
		return entity == null ? null : MOBS.get(entity.getId());
	}

	/** Called when a mob is first seen (with its first known health). */
	public static void onMobSpawn(Consumer<SkyBlockMob> listener) {
		SPAWN.add(listener);
	}

	/** Called when a mob is gone (dead, unloaded or its tag disappeared), with the last known state. */
	public static void onMobDespawn(Consumer<SkyBlockMob> listener) {
		DESPAWN.add(listener);
	}

	/** Parses a name tag (formatting already removed) into a mob without entity, or null if it is not a mob tag. */
	public static SkyBlockMob parse(String tag, Entity entity) {
		Matcher m = TAG.matcher(tag.strip());
		if (!m.matches()) return null;
		boolean starred = tag.indexOf('✯') >= 0;
		String name = m.group(3).strip();
		boolean corrupted = tag.indexOf('♨') >= 0 || name.startsWith("Corrupted");
		int level = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
		long hp = amount(m.group(4));
		long max = m.group(5) == null ? 0 : amount(m.group(5));
		return new SkyBlockMob(name, level, hp, max, starred, corrupted, entity);
	}

	private static long amount(String s) {
		double v = TextUtil.parseNumber(s);
		return Double.isNaN(v) ? 0 : Math.round(v);
	}

	// ---------------------------------------------------------------- scan

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !SkyBlock.inSkyBlock()) {
			if (!MOBS.isEmpty()) despawnAll();
			return;
		}
		Map<Integer, SkyBlockMob> next = new HashMap<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
			String text = TextUtil.strip(stand.getCustomName().getString());
			if (text.indexOf('❤') < 0) continue;
			SkyBlockMob parsed = parse(text, null);
			if (parsed == null) continue;
			Entity target = nearestBelow(mc, stand);
			if (target == null) continue;
			next.put(target.getId(), new SkyBlockMob(parsed.name(), parsed.level(), parsed.hp(), parsed.maxHp(),
				parsed.starred(), parsed.corrupted(), target));
		}

		for (Map.Entry<Integer, SkyBlockMob> e : MOBS.entrySet()) {
			if (!next.containsKey(e.getKey())) fire(DESPAWN, e.getValue());
		}
		for (Map.Entry<Integer, SkyBlockMob> e : next.entrySet()) {
			if (!MOBS.containsKey(e.getKey())) fire(SPAWN, e.getValue());
		}
		MOBS.clear();
		MOBS.putAll(next);
	}

	private static void despawnAll() {
		List<SkyBlockMob> gone = List.copyOf(MOBS.values());
		MOBS.clear();
		for (SkyBlockMob mob : gone) fire(DESPAWN, mob);
	}

	private static void fire(List<Consumer<SkyBlockMob>> listeners, SkyBlockMob mob) {
		for (Consumer<SkyBlockMob> l : listeners) {
			try {
				l.accept(mob);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Mob listener failed", e);
			}
		}
	}

	private static Entity nearestBelow(Minecraft mc, ArmorStand stand) {
		AABB box = new AABB(stand.getX() - 1, stand.getY() - 3.2, stand.getZ() - 1, stand.getX() + 1, stand.getY() + 0.5, stand.getZ() + 1);
		Entity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity c : mc.level.getEntitiesOfClass(LivingEntity.class, box, x -> true)) {
			if (c instanceof ArmorStand || c == mc.player) continue;
			// Dungeon mobs with player models have no tab list entry; real players do.
			if (c instanceof Player p && mc.getConnection() != null && mc.getConnection().getPlayerInfo(p.getUUID()) != null) continue;
			double dx = c.getX() - stand.getX(), dz = c.getZ() - stand.getZ();
			double d = dx * dx + dz * dz;
			if (d < bestDist) {
				bestDist = d;
				best = c;
			}
		}
		return best;
	}
}
