package dev.janisfox.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Lists flares and power orbs around the player. Their name stands read like {@code Overflux Power Orb} with a timer
 * such as {@code 18s} in the same text or on the stand just below or above; the stands are scanned twice a second.
 */
public final class Deployables {
	private record Found(String name, int seconds, double distance, boolean inRange) {}

	// "Overflux Power Orb", "Mana Flux Power Orb", "Radiant Power Orb", "Plasmaflux Power Orb"
	private static final Pattern ORB = Patterns.compile("combat.Deployables.ORB", "(?i)(Radiant|Mana Flux|Overflux|Plasmaflux) Power Orb");
	// "Warning Flare", "Alert Flare", "SOS Flare"
	private static final Pattern FLARE = Patterns.compile("combat.Deployables.FLARE", "(?i)(Warning|Alert|SOS) Flare");
	// "18s", "Overflux Power Orb 18s"
	private static final Pattern TIME = Patterns.compile("combat.Deployables.TIME", "(?:^|\\s)(\\d{1,3})s$");

	private static volatile List<Found> found = List.of();
	private static int ticks;

	private Deployables() {}

	public static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			scan(mc);
		});
		TextHud.of("combat.deployables", "Deployables", Deployables::lines)
			.title("Deployables")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.02f, 0.3f)
			.showWhen(() -> CombatSettings.DEPLOYABLES.isEnabled() && SkyBlock.inSkyBlock() && !found.isEmpty())
			.register();
	}

	private static void scan(Minecraft mc) {
		if (mc.level == null || mc.player == null || !SkyBlock.inSkyBlock() || !CombatSettings.DEPLOYABLES.isEnabled()) {
			found = List.of();
			return;
		}
		List<ArmorStand> stands = new ArrayList<>();
		List<String> texts = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof ArmorStand s && s.hasCustomName() && s.distanceToSqr(mc.player) < 80 * 80) {
				stands.add(s);
				texts.add(TextUtil.strip(s.getCustomName().getString()).strip());
			}
		}
		List<Found> out = new ArrayList<>(2);
		for (int i = 0; i < stands.size(); i++) {
			String text = texts.get(i);
			Matcher m = ORB.matcher(text);
			boolean orb = m.find();
			String name;
			if (orb) name = m.group(1) + " orb";
			else {
				m = FLARE.matcher(text);
				if (!m.find()) continue;
				name = m.group(1) + " flare";
			}
			ArmorStand s = stands.get(i);
			int secs = seconds(text);
			for (int j = 0; secs < 0 && j < stands.size(); j++) {
				ArmorStand o = stands.get(j);
				double dx = o.getX() - s.getX(), dz = o.getZ() - s.getZ(), dy = o.getY() - s.getY();
				if (j != i && dx * dx + dz * dz < 0.5 && Math.abs(dy) < 1.6) secs = seconds(texts.get(j));
			}
			double dist = Math.sqrt(s.distanceToSqr(mc.player));
			out.add(new Found(name, secs, dist, dist <= (orb ? 18 : 40)));
		}
		found = out;
	}

	private static int seconds(String text) {
		Matcher t = TIME.matcher(text);
		return t.find() ? Integer.parseInt(t.group(1)) : -1;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(found.size());
		for (Found f : found) {
			String time = f.seconds() >= 0 ? f.seconds() + "s" : "?";
			out.add(Component.literal(String.format(Locale.ROOT, "%s %s (%.0fm)%s", f.name(), time, f.distance(), f.inRange() ? " in range" : ""))
				.withStyle(s -> s.withColor(f.inRange() ? t.success() & 0xFFFFFF : t.textMuted() & 0xFFFFFF)));
		}
		return out;
	}
}
