package dev.janisfox.slayer;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import dev.janisfox.render.Glow;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Client-side glow for mobs, found through their name armor stands. SkyBlock puts mob names on separate armor stands
 * above the entity, so every few ticks the stands whose name matches (a star {@code ✯}, a configured name, or
 * {@code Spawned by: <you>}) are mapped to the nearest living entity below them. The map id to color is replaced
 * wholesale and read through a {@link Glow} rule (core {@code EntityGlowMixin}); information display only.
 */
public final class MobHighlight {
	private static final int SCAN_TICKS = 5;
	private static final Int2IntOpenHashMap EMPTY = new Int2IntOpenHashMap();

	private static volatile Int2IntOpenHashMap marked = EMPTY;
	private static int ticks;

	private MobHighlight() {}

	public static void init() {
		Glow.register(e -> isMarked(e.getId()), e -> color(e.getId()));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < SCAN_TICKS) return;
			ticks = 0;
			scan(mc);
		});
	}

	/** True when anything is marked (cheap pre-check for the mixins). */
	public static boolean any() {
		return !marked.isEmpty();
	}

	public static boolean isMarked(int entityId) {
		return marked.containsKey(entityId);
	}

	/** Outline color (RGB) of a marked entity. */
	public static int color(int entityId) {
		return marked.get(entityId);
	}

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !SkyBlock.inSkyBlock() || !SlayerSettings.HIGHLIGHT.isEnabled()) {
			marked = EMPTY;
			return;
		}
		boolean starred = SlayerSettings.HL_STARRED.get(), named = SlayerSettings.HL_NAMED.get(), boss = SlayerSettings.HL_BOSS.get();
		List<String> names = named ? SlayerSettings.HL_NAMES.get() : List.of();
		String spawnedBy = "Spawned by: " + mc.player.getGameProfile().name();

		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
			String s = TextUtil.strip(stand.getCustomName().getString());
			int color = 0;
			if (boss && s.contains(spawnedBy)) color = BossHelpers.tint(SlayerSettings.HL_BOSS_COLOR.get());
			else if (starred && s.indexOf('✯') >= 0 && !s.contains("Magic Find")) color = SlayerSettings.HL_STARRED_COLOR.get();
			else if (named) {
				String lower = s.toLowerCase(Locale.ROOT);
				for (String n : names) {
					if (lower.contains(n.toLowerCase(Locale.ROOT))) {
						color = SlayerSettings.HL_NAMED_COLOR.get();
						break;
					}
				}
			}
			if (color == 0) continue;
			Entity target = nearestBelow(mc, stand);
			if (target != null) next.put(target.getId(), color & 0xFFFFFF);
		}
		marked = next.isEmpty() ? EMPTY : next;
	}

	private static Entity nearestBelow(Minecraft mc, ArmorStand stand) {
		AABB box = new AABB(stand.getX() - 1, stand.getY() - 3.2, stand.getZ() - 1, stand.getX() + 1, stand.getY() + 0.5, stand.getZ() + 1);
		Entity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity c : mc.level.getEntitiesOfClass(LivingEntity.class, box, x -> true)) {
			if (c instanceof ArmorStand || c == mc.player) continue;
			if (c instanceof Player p && isRealPlayer(mc, p.getUUID())) continue;
			double dx = c.getX() - stand.getX(), dz = c.getZ() - stand.getZ();
			double d = dx * dx + dz * dz;
			if (d < bestDist) {
				bestDist = d;
				best = c;
			}
		}
		return best;
	}

	/** Dungeon mobs with player models are NPC entities without tab list entry; real players have one. */
	private static boolean isRealPlayer(Minecraft mc, UUID id) {
		return mc.getConnection() != null && mc.getConnection().getPlayerInfo(id) != null;
	}
}
