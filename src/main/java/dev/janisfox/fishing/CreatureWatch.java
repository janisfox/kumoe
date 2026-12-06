package dev.janisfox.fishing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Sea creatures that are alive right now, found through {@link MobDetector}: health and time alive in a HUD, a ring of
 * the 30 block loot share range around each, and a barn timer (how many are alive and since when). Display only.
 */
final class CreatureWatch {
	/** Radius inside which others share loot with the player who spawned the creature. */
	private static final double LOOT_SHARE = 30;
	private static final int SEGMENTS = 40;
	private static final double[] COS = new double[SEGMENTS + 1], SIN = new double[SEGMENTS + 1];

	static {
		for (int i = 0; i <= SEGMENTS; i++) {
			COS[i] = Math.cos(2 * Math.PI * i / SEGMENTS);
			SIN[i] = Math.sin(2 * Math.PI * i / SEGMENTS);
		}
	}

	private static final Map<Integer, Long> SPAWNED = new HashMap<>();

	private CreatureWatch() {}

	static void init() {
		MobDetector.onMobSpawn(m -> {
			if (SeaCreatures.isCreature(m.name())) SPAWNED.put(m.entity().getId(), System.currentTimeMillis());
		});
		MobDetector.onMobDespawn(m -> SPAWNED.remove(m.entity().getId()));
		TextHud.of("fishing.creature_info", "Sea creature info", CreatureWatch::lines)
			.title("Sea creatures")
			.refreshTicks(4)
			.minWidth(120)
			.at(0.7f, 0.4f)
			.showWhen(() -> FishingModule.CREATURE_INFO.isEnabled() && SkyBlock.inSkyBlock())
			.register();
		TextHud.of("fishing.barn", "Barn fishing timer", CreatureWatch::barnLines)
			.title("Barn fishing")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.7f, 0.25f)
			.showWhen(() -> FishingModule.BARN.isEnabled() && isBarn())
			.register();
		WorldRender.onRender(CreatureWatch::render);
	}

	private static boolean isBarn() {
		return SkyBlock.isOn(Island.FARMING_ISLANDS) || SkyBlock.area().toLowerCase(Locale.ROOT).contains("barn");
	}

	private static List<SkyBlockMob> alive() {
		List<SkyBlockMob> out = new ArrayList<>(4);
		for (SkyBlockMob m : MobDetector.mobs()) if (SPAWNED.containsKey(m.entity().getId())) out.add(m);
		return out;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(4);
		long now = System.currentTimeMillis();
		for (SkyBlockMob m : alive()) {
			if (out.size() >= 6) break;
			String hp = m.maxHp() > 0 ? TextUtil.formatCoinsShort(m.hp()) + "/" + TextUtil.formatCoinsShort(m.maxHp())
				: TextUtil.formatCoinsShort(m.hp());
			long secs = (now - SPAWNED.getOrDefault(m.entity().getId(), now)) / 1000;
			boolean rare = SeaCreatures.isRare(m.name());
			out.add(Component.literal(m.name() + " ").withColor(rare ? t.accent() : t.text())
				.append(Component.literal(hp + "  " + secs + "s").withColor(t.textMuted())));
		}
		return out;
	}

	private static List<Component> barnLines() {
		List<SkyBlockMob> mobs = alive();
		if (mobs.isEmpty()) return List.of();
		long first = Long.MAX_VALUE;
		for (SkyBlockMob m : mobs) first = Math.min(first, SPAWNED.getOrDefault(m.entity().getId(), Long.MAX_VALUE));
		long secs = (System.currentTimeMillis() - first) / 1000;
		Theme t = Theme.current;
		return List.of(Component.literal(mobs.size() + " alive").withColor(t.text()),
			Component.literal("first " + secs / 60 + "m " + secs % 60 + "s ago").withColor(t.textMuted()));
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!FishingModule.LOOT_SPHERE.isEnabled() || Minecraft.getInstance().player == null) return;
		int argb = FishingModule.SPHERE_COLOR.argb() | 0xFF000000;
		int drawn = 0;
		for (SkyBlockMob m : alive()) {
			if (drawn++ >= 3) break;
			if (ctx.distanceTo(m.entity().position()) > 80) continue;
			Vec3 c = m.entity().position();
			Vec3 prev = new Vec3(c.x + LOOT_SHARE, c.y + 0.1, c.z);
			for (int i = 1; i <= SEGMENTS; i++) {
				Vec3 next = new Vec3(c.x + COS[i] * LOOT_SHARE, c.y + 0.1, c.z + SIN[i] * LOOT_SHARE);
				ctx.line(prev, next, argb, 2f, false);
				prev = next;
			}
		}
	}
}
