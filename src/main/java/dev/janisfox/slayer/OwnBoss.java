package dev.janisfox.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the player's own slayer boss, the slayer minibosses nearby and everything around them. Every few ticks this
 * class scans the named entities (armor stands, text displays, mobs with a custom name) once and publishes:
 * <ul>
 *   <li>the own boss entity, its {@link SkyBlockMob} (when {@link MobDetector} knows it) and the texts of the tags
 *       around it (phase info such as hit counts or attunement),</li>
 *   <li>the slayer minibosses in range (names from the highlight list),</li>
 *   <li>the entity ids that {@link BossHide} should stop drawing (other players' bosses, irrelevant mobs).</li>
 * </ul>
 *
 * <p>Own boss, first match wins:
 * <ol>
 *   <li>a {@code Spawned by: <you>} tag; the boss is the mob it rides or the best match below it,</li>
 *   <li>while the sidebar says "Slay the boss!": the closest mob of the boss's entity type that the server makes glow
 *       (Hypixel outlines your own boss),</li>
 *   <li>same, the closest mob of that type whose tag contains the boss name (may pick someone else's boss when
 *       several are close).</li>
 * </ol>
 * Information only; nothing is sent.
 */
public final class OwnBoss {
	private static final int SCAN_TICKS = 5;
	/** Fallback search radius around the player. */
	private static final double FALLBACK_RANGE = 24;
	private static final double MINIBOSS_RANGE = 48;

	private static volatile Entity entity;
	private static volatile String foundBy = "-";
	private static volatile List<Entity> minibosses = List.of();
	private static volatile List<String> texts = List.of();
	private static volatile IntOpenHashSet hidden = new IntOpenHashSet();
	private static long spawnedAtMs;
	private static long maxHp;
	private static int ticks;

	private OwnBoss() {}

	public static void init() {
		Safe.endTick(mc -> {
			if (++ticks < SCAN_TICKS) return;
			ticks = 0;
			scan(mc);
		});
		WorldRender.onRender(OwnBoss::renderLines);
	}

	/** The own boss entity, or null. */
	public static Entity entity() { return entity; }
	/** Slayer minibosses in range (names from the highlight list). */
	public static List<Entity> minibosses() { return minibosses; }
	/** The own boss as the mob detector sees it, or null. */
	public static SkyBlockMob mob() { return MobDetector.of(entity); }
	/** Stripped texts of the name tags within a few blocks of the own boss. */
	public static List<String> texts() { return texts; }
	/** Millis since the boss was first seen, 0 when none. */
	public static long ageMs() { return entity == null || spawnedAtMs == 0 ? 0 : System.currentTimeMillis() - spawnedAtMs; }
	/** Highest health seen on the current boss (when the tag shows no maximum). */
	public static long maxHp() { return maxHp; }
	/** True when {@link BossHide} should not draw this entity. */
	public static boolean hides(int entityId) { return !hidden.isEmpty() && hidden.contains(entityId); }
	public static boolean anyHidden() { return !hidden.isEmpty(); }

	// ---------------------------------------------------------------- line

	private static void renderLines(WorldRender.Ctx ctx) {
		if (!BossSettings.OWN_LINE.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Entity boss = entity;
		if (boss != null && boss.isAlive()) ctx.lineFromCrosshair(center(boss), 0xFF000000 | BossSettings.OWN_LINE_COLOR.get(), 2f, true);
		if (!BossSettings.LINE_MINIBOSSES.get()) return;
		int color = 0xFF000000 | BossSettings.LINE_MINIBOSS_COLOR.get();
		for (Entity e : minibosses) if (e.isAlive()) ctx.lineFromCrosshair(center(e), color, 2f, true);
	}

	private static Vec3 center(Entity e) {
		return e.getPosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, e.getBbHeight() / 2, 0);
	}

	// ---------------------------------------------------------------- scan

	private record Tag(Entity entity, String text) {}

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !SkyBlock.inSkyBlock()) {
			clear();
			return;
		}
		boolean hideOthers = BossSettings.HIDE_OTHERS.isEnabled();
		boolean hideMobs = BossSettings.HIDE_IRRELEVANT.isEnabled();
		String me = mc.player.getGameProfile().name();

		List<Tag> tags = new ArrayList<>();
		Entity own = null;
		String how = "-";
		IntOpenHashSet hide = new IntOpenHashSet();
		List<Entity> others = new ArrayList<>();
		List<Entity> minis = new ArrayList<>();
		IntOpenHashSet miniIds = new IntOpenHashSet();
		List<String> miniNames = SlayerSettings.HL_NAMES.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			String text = SlayerEntities.nameOf(e);
			if (text == null) continue;
			tags.add(new Tag(e, text));
			String by = SlayerEntities.spawnedBy(text);
			if (by != null) {
				Entity boss = SlayerEntities.mobOfTag(mc, e);
				if (boss == null) continue;
				if (by.equalsIgnoreCase(me)) {
					own = boss;
					how = "spawned-by tag";
				} else {
					others.add(boss);
				}
				continue;
			}
			if (e.distanceToSqr(mc.player) < MINIBOSS_RANGE * MINIBOSS_RANGE && containsAny(text, miniNames)) {
				Entity mob = e instanceof LivingEntity && !(e instanceof ArmorStand) ? e : SlayerEntities.mobOfTag(mc, e);
				if (mob != null && miniIds.add(mob.getId())) minis.add(mob);
			}
		}
		if (own == null) {
			SlayerQuest.Quest q = SlayerQuest.current();
			if (q != null && q.state() == SlayerQuest.State.BOSS) {
				Class<? extends Entity> type = SlayerEntities.typeOf(q.boss());
				own = closest(mc, type, SlayerEntities::serverGlowing, others);
				if (own != null) {
					how = "server glow";
				} else {
					String bossName = q.boss().toLowerCase(Locale.ROOT);
					List<Entity> named = new ArrayList<>();
					for (Tag t : tags) {
						if (!t.text().toLowerCase(Locale.ROOT).contains(bossName)) continue;
						Entity mob = t.entity() instanceof LivingEntity && !(t.entity() instanceof ArmorStand) ? t.entity() : SlayerEntities.mobOfTag(mc, t.entity());
						if (mob != null) named.add(mob);
					}
					own = closest(mc, type, named::contains, others);
					if (own != null) how = "boss name tag (closest)";
				}
			}
		}
		Entity ownBoss = own;
		minis.removeIf(m -> m == ownBoss);

		if (own == null || (entity != null && entity.getId() != own.getId())) {
			spawnedAtMs = own == null ? 0 : System.currentTimeMillis();
			maxHp = 0;
		}
		if (own != null && spawnedAtMs == 0) spawnedAtMs = System.currentTimeMillis();
		entity = own;
		foundBy = how;
		minibosses = minis;

		if (own != null) {
			List<String> near = new ArrayList<>();
			for (Tag t : tags) {
				if (t.entity() != own && near(t.entity(), own, 4.5)) near.add(t.text());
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
				for (Tag t : tags) if (near(t.entity(), boss, 4.5)) hide.add(t.entity().getId());
			}
		}
		if (hideMobs && own != null) {
			for (SkyBlockMob mob : MobDetector.mobs()) {
				Entity e = mob.entity();
				if (e == null || e.getId() == own.getId() || relevant(mob) || e.distanceToSqr(own) < 9) continue;
				hide.add(e.getId());
				for (Tag t : tags) if (t.entity() instanceof ArmorStand && near(t.entity(), e, 2.5)) hide.add(t.entity().getId());
			}
		}
		hidden = hide;
	}

	/** Closest living entity of {@code type} (any when null) within the fallback range that passes {@code test}. */
	private static Entity closest(Minecraft mc, Class<? extends Entity> type, java.util.function.Predicate<Entity> test, List<Entity> exclude) {
		Entity best = null;
		double bestDist = FALLBACK_RANGE * FALLBACK_RANGE;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e == mc.player || !e.isAlive()) continue;
			if (type != null && !type.isInstance(e)) continue;
			if (e instanceof net.minecraft.world.entity.player.Player p && SlayerEntities.isRealPlayer(mc, p)) continue;
			if (exclude.contains(e) || !test.test(e)) continue;
			double d = e.distanceToSqr(mc.player);
			if (d < bestDist) {
				bestDist = d;
				best = e;
			}
		}
		return best;
	}

	private static boolean containsAny(String text, List<String> names) {
		String lower = text.toLowerCase(Locale.ROOT);
		for (String n : names) if (!n.isBlank() && lower.contains(n.toLowerCase(Locale.ROOT))) return true;
		return false;
	}

	/** Minions of the slayer: names in the highlight list count as relevant. */
	private static boolean relevant(SkyBlockMob mob) {
		return containsAny(mob.name(), SlayerSettings.HL_NAMES.get());
	}

	private static boolean near(Entity tag, Entity target, double maxDy) {
		double dx = tag.getX() - target.getX(), dz = tag.getZ() - target.getZ();
		double dy = tag.getY() - target.getY();
		return dx * dx + dz * dz < 2.25 && dy > -1 && dy < maxDy;
	}

	private static void clear() {
		entity = null;
		foundBy = "-";
		minibosses = List.of();
		texts = List.of();
		spawnedAtMs = 0;
		if (!hidden.isEmpty()) hidden = new IntOpenHashSet();
	}

	// ---------------------------------------------------------------- debug

	/** How the boss was found, the tags around the player and the living entities close by, for {@code /kumoe debug boss}. */
	public static List<String> debugDump() {
		List<String> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return List.of("not in a world");
		SlayerQuest.Quest q = SlayerQuest.current();
		out.add("me: " + mc.player.getGameProfile().name() + ", in SkyBlock: " + SkyBlock.inSkyBlock() + ", quest: "
			+ (q == null ? "none" : q.boss() + " " + q.tier() + " " + q.state()) + ", expected type: "
			+ (q == null || SlayerEntities.typeOf(q.boss()) == null ? "-" : SlayerEntities.typeOf(q.boss()).getSimpleName()));
		out.add("own boss: " + SlayerEntities.describe(entity) + " via " + foundBy + ", mob detector: "
			+ (mob() == null ? "-" : mob().name() + " " + mob().hp() + "/" + mob().maxHp()));
		out.add("line on: " + BossSettings.OWN_LINE.isEnabled() + " (minibosses: " + BossSettings.LINE_MINIBOSSES.get() + "), highlight on: "
			+ SlayerSettings.HIGHLIGHT.isEnabled() + ", minibosses found: " + minibosses.size());
		for (Entity m : minibosses) out.add("  miniboss: " + SlayerEntities.describe(m) + " \"" + SlayerEntities.nameOf(m) + "\"");

		double r = 12;
		out.add("named entities within " + (int) r + " blocks:");
		int n = 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || e.distanceToSqr(mc.player) > r * r) continue;
			String text = SlayerEntities.nameOf(e);
			if (text == null) continue;
			if (++n > 30) break;
			out.add("  \"" + text + "\" on " + SlayerEntities.describe(e)
				+ (e.getVehicle() != null ? " riding " + SlayerEntities.describe(e.getVehicle()) : ""));
		}
		if (n == 0) out.add("  none");
		out.add("living entities within " + (int) r + " blocks:");
		n = 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e == mc.player || e.distanceToSqr(mc.player) > r * r) continue;
			if (++n > 30) break;
			out.add("  " + SlayerEntities.describe(e) + (e.getPassengers().isEmpty() ? "" : " passengers " + e.getPassengers().size()));
		}
		if (n == 0) out.add("  none");
		return out;
	}
}
