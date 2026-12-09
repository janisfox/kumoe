package dev.janisfox.slayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

/**
 * DPS meter from damage splash armor stands near you: damage per second over the last few seconds, the current fight's
 * total and its length. A fight ends after a few seconds without new splashes. Other players' hits near you show splashes
 * too, so in a crowd this counts everyone's damage; the radius setting keeps it to what you are fighting.
 */
final class DpsMeter {
	static final Feature FEATURE = Features.register(new Feature("slayer.dps", Category.SLAYER, "DPS meter")
		.description("Damage per second from the damage numbers near you, with the fight total. Counts every splash in range, also other players' hits.")
		.defaultEnabled(false));
	static final IntSetting RADIUS = Settings.register(new IntSetting("slayer.dps.radius", Category.SLAYER, "Radius (blocks)", 16, 4, 48)
		.description("Only damage numbers within this distance count.").parent(FEATURE));
	static final IntSetting WINDOW = Settings.register(new IntSetting("slayer.dps.window", Category.SLAYER, "Window (seconds)", 5, 1, 30)
		.description("DPS is averaged over this many seconds.").parent(FEATURE));

	// "✧12,345,678✧" (crit), "12,345", "12,345⚔" (same shapes as DamageSplash)
	private static final Pattern DAMAGE = Pattern.compile("^(✧)?\\s*(\\d[\\d,]*)\\s*(✧|[^\\d\\s,]{0,3})?$");
	private static final long FIGHT_GAP_MS = 4000;

	private record Hit(long time, double damage) {}

	private static final ArrayDeque<Hit> HITS = new ArrayDeque<>();
	private static final java.util.Map<Integer, Long> SEEN = new java.util.HashMap<>();
	private static Object seenLevel;
	private static double fightTotal, lastFightTotal;
	private static long fightStart, lastHit, lastFightMs;
	private static double peak;
	private static List<Component> lines = List.of();

	private DpsMeter() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(DpsMeter::tick);
		TextHud.of("slayer.dps", "DPS meter", () -> lines)
			.title("DPS")
			.refreshTicks(5)
			.minWidth(90)
			.at(0.75f, 0.55f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock() && !lines.isEmpty())
			.register();
	}

	private static void tick(Minecraft mc) {
		if (!FEATURE.isEnabled() || mc.level == null || mc.player == null || !SkyBlock.inSkyBlock()) {
			if (!lines.isEmpty()) lines = List.of();
			return;
		}
		long now = System.currentTimeMillis();
		if (mc.level != seenLevel) {
			seenLevel = mc.level;
			SEEN.clear();
		}
		double r = RADIUS.value();
		AABB box = mc.player.getBoundingBox().inflate(r, r, r);
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, box, ArmorStand::hasCustomName)) {
			if (SEEN.containsKey(s.getId())) continue;
			Matcher m = DAMAGE.matcher(TextUtil.strip(s.getCustomName().getString()).strip());
			if (!m.matches()) continue;
			SEEN.put(s.getId(), now);
			double dmg;
			try {
				dmg = Double.parseDouble(m.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				continue;
			}
			if (now - lastHit > FIGHT_GAP_MS) {
				if (fightTotal > 0) {
					lastFightTotal = fightTotal;
					lastFightMs = lastHit - fightStart;
				}
				fightTotal = 0;
				fightStart = now;
				peak = 0;
			}
			HITS.addLast(new Hit(now, dmg));
			fightTotal += dmg;
			lastHit = now;
		}
		// Splash stands live about a second; forget ids well after that.
		if (SEEN.size() > 500) SEEN.values().removeIf(t -> now - t > 30_000);
		long window = WINDOW.value() * 1000L;
		while (!HITS.isEmpty() && now - HITS.peekFirst().time() > window) HITS.removeFirst();
		if (mc.level.getGameTime() % 5 == 0) lines = build(now, window);
	}

	private static List<Component> build(long now, long window) {
		if (lastHit == 0) return List.of();
		double sum = 0;
		for (Hit h : HITS) sum += h.damage();
		boolean inFight = now - lastHit <= FIGHT_GAP_MS;
		long fightMs = Math.max(1000, (inFight ? now : lastHit) - fightStart);
		double dps = inFight ? sum / Math.min(window, fightMs) * 1000 : 0;
		peak = Math.max(peak, dps);
		List<Component> out = new ArrayList<>(4);
		if (inFight) {
			out.add(Component.literal("§7DPS §f" + DamageSplash.compact(dps) + " §8(peak " + DamageSplash.compact(peak) + ")"));
			out.add(Component.literal("§7Fight §f" + DamageSplash.compact(fightTotal) + " §8in " + fightMs / 1000 + "s"));
		} else if (fightTotal > 0) {
			out.add(Component.literal("§7Last fight §f" + DamageSplash.compact(fightTotal) + " §8in " + fightMs / 1000 + "s"));
			out.add(Component.literal("§7Average §f" + DamageSplash.compact(fightTotal / (fightMs / 1000.0)) + "/s"));
		} else if (lastFightTotal > 0) {
			out.add(Component.literal("§7Last fight §f" + DamageSplash.compact(lastFightTotal) + " §8in " + lastFightMs / 1000 + "s"));
		}
		return out;
	}
}
