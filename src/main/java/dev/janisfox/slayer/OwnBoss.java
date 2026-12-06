package dev.janisfox.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Finds the player's own slayer boss and everything around it. SkyBlock marks a boss with a name tag
 * {@code Spawned by: <name>} on an armor stand; the boss is the living entity below it. Every few ticks this class
 * scans the named armor stands once and publishes:
 * <ul>
 *   <li>the own boss entity, its {@link SkyBlockMob} (when {@link MobDetector} knows it) and the texts of the stands
 *       around it (phase info such as hit counts or attunement),</li>
 *   <li>the entity ids that {@link BossHide} should stop drawing (other players' bosses, irrelevant mobs).</li>
 * </ul>
 * Information only; nothing is sent.
 */
public final class OwnBoss {
	private static final int SCAN_TICKS = 5;
	// "Spawned by: Steve"
	private static final Pattern SPAWNED_BY = Pattern.compile("^Spawned by: (\\S+)$");

	private static volatile Entity entity;
	private static volatile List<String> texts = List.of();
	private static volatile IntOpenHashSet hidden = new IntOpenHashSet();
	private static long spawnedAtMs;
	private static long maxHp;
	private static int ticks;

	private OwnBoss() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < SCAN_TICKS) return;
			ticks = 0;
			scan(mc);
		});
	}

	/** The own boss entity, or null. */
	public static Entity entity() { return entity; }
	/** The own boss as the mob detector sees it, or null. */
	public static SkyBlockMob mob() { return MobDetector.of(entity); }
	/** Stripped texts of the name stands within a few blocks of the own boss. */
	public static List<String> texts() { return texts; }
	/** Millis since the boss was first seen, 0 when none. */
	public static long ageMs() { return entity == null || spawnedAtMs == 0 ? 0 : System.currentTimeMillis() - spawnedAtMs; }
	/** Highest health seen on the current boss (when the tag shows no maximum). */
	public static long maxHp() { return maxHp; }
	/** True when {@link BossHide} should not draw this entity. */
	public static boolean hides(int entityId) { return !hidden.isEmpty() && hidden.contains(entityId); }
	public static boolean anyHidden() { return !hidden.isEmpty(); }

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !SkyBlock.inSkyBlock()) {
			clear();
			return;
		}
		boolean hideOthers = BossSettings.HIDE_OTHERS.isEnabled();
		boolean hideMobs = BossSettings.HIDE_IRRELEVANT.isEnabled();
		String me = mc.player.getGameProfile().name();

		List<ArmorStand> stands = new ArrayList<>();
		Entity own = null;
		IntOpenHashSet hide = new IntOpenHashSet();
		List<Entity> others = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
			stands.add(stand);
			Matcher m = SPAWNED_BY.matcher(TextUtil.strip(stand.getCustomName().getString()).strip());
			if (!m.matches()) continue;
			Entity boss = nearestBelow(mc, stand);
			if (boss == null) continue;
			if (m.group(1).equals(me)) own = boss;
			else others.add(boss);
		}

		if (own == null || (entity != null && entity.getId() != own.getId())) {
			spawnedAtMs = own == null ? 0 : System.currentTimeMillis();
			maxHp = 0;
		}
		if (own != null && spawnedAtMs == 0) spawnedAtMs = System.currentTimeMillis();
		entity = own;

		if (own != null) {
			List<String> near = new ArrayList<>();
			for (ArmorStand s : stands) {
				if (near(s, own, 3.5)) near.add(TextUtil.strip(s.getCustomName().getString()).strip());
			}
			texts = near;
			SkyBlockMob mob = MobDetector.of(own);
			if (mob != null) maxHp = Math.max(maxHp, Math.max(mob.hp(), mob.maxHp()));
		} else {
			texts = List.of();
		}

		if (hideOthers) {
			for (Entity boss : others) {
				hide.add(boss.getId());
				for (ArmorStand s : stands) if (near(s, boss, 3.5)) hide.add(s.getId());
			}
		}
		if (hideMobs && own != null) {
			for (SkyBlockMob mob : MobDetector.mobs()) {
				Entity e = mob.entity();
				if (e == null || e.getId() == own.getId() || relevant(mob) || e.distanceToSqr(own) < 9) continue;
				hide.add(e.getId());
				for (ArmorStand s : stands) if (near(s, e, 2.5)) hide.add(s.getId());
			}
		}
		hidden = hide;
	}

	/** Minions of the slayer: names in the highlight list count as relevant. */
	private static boolean relevant(SkyBlockMob mob) {
		String n = mob.name().toLowerCase(java.util.Locale.ROOT);
		for (String name : SlayerSettings.HL_NAMES.get()) {
			if (n.contains(name.toLowerCase(java.util.Locale.ROOT))) return true;
		}
		return false;
	}

	private static boolean near(Entity stand, Entity target, double maxDy) {
		double dx = stand.getX() - target.getX(), dz = stand.getZ() - target.getZ();
		double dy = stand.getY() - target.getY();
		return dx * dx + dz * dz < 2.25 && dy > -1 && dy < maxDy;
	}

	private static void clear() {
		entity = null;
		texts = List.of();
		spawnedAtMs = 0;
		if (!hidden.isEmpty()) hidden = new IntOpenHashSet();
	}

	private static Entity nearestBelow(Minecraft mc, ArmorStand stand) {
		AABB box = new AABB(stand.getX() - 1, stand.getY() - 3.2, stand.getZ() - 1, stand.getX() + 1, stand.getY() + 0.5, stand.getZ() + 1);
		Entity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity c : mc.level.getEntitiesOfClass(LivingEntity.class, box, x -> true)) {
			if (c instanceof ArmorStand || c == mc.player) continue;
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
