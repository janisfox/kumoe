package dev.janisfox.rift;

import dev.janisfox.util.LabelCache;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blood effigies, found from their hologram armor stands: one that says {@code Break it!} is marked, one that shows a
 * respawn countdown is remembered so the countdown stays visible from farther away than the hologram renders.
 */
final class Effigies {
	/** Hologram: {@code "Respawn 12m34s (or click!)"} (unverified spacing). */
	private static final Pattern RESPAWN = Patterns.compile("rift.Effigies.RESPAWN", "^Respawn (.+?) \\(or click!\\)$");
	private static final Pattern DURATION = Patterns.compile("rift.Effigies.DURATION", "(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?");
	private static final double SAME = 2;

	private record Stand(Vec3 pos, boolean ready, long readyAt) {}

	private static final List<Stand> KNOWN = new ArrayList<>();
	private static int ticks;

	private Effigies() {}

	static void init() {
		SkyBlock.onIslandChange(i -> KNOWN.clear());
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!RiftModule.EFFIGIES.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT) || mc.level == null) return;
			scan(mc);
		});
		WorldRender.onRender(Effigies::render);
	}

	private static void scan(Minecraft mc) {
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			String name = TextUtil.clean(e.getCustomName().getString()).trim();
			Vec3 p = e.position();
			if (name.equals("Break it!")) {
				put(new Stand(p, true, 0));
			} else {
				Matcher m = RESPAWN.matcher(name);
				if (m.matches()) {
					long ms = duration(m.group(1));
					if (ms > 0) put(new Stand(p, false, System.currentTimeMillis() + ms));
				}
			}
		}
	}

	private static void put(Stand s) {
		KNOWN.removeIf(o -> o.pos.distanceToSqr(s.pos) < SAME * SAME);
		KNOWN.add(s);
	}

	private static long duration(String s) {
		Matcher m = DURATION.matcher(s.trim());
		if (!m.matches()) return -1;
		long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
		long min = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
		long sec = m.group(3) == null ? 0 : Long.parseLong(m.group(3));
		return ((h * 60 + min) * 60 + sec) * 1000;
	}

	private static int lastSecs = -1;
	private static String lastLabel = "";

	private static String effigyLabel(int secs) {
		if (secs != lastSecs) {
			lastSecs = secs;
			lastLabel = "Effigy " + RiftTimer.format(secs);
		}
		return lastLabel;
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!RiftModule.EFFIGIES.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT)) return;
		long now = System.currentTimeMillis();
		var theme = dev.janisfox.ui.Theme.current;
		int danger = theme.danger();
		for (Stand s : KNOWN) {
			Vec3 c = s.pos.add(0, 1, 0);
			if (s.ready || now >= s.readyAt) {
				ctx.box(new AABB(c.x - 0.5, c.y - 0.5, c.z - 0.5, c.x + 0.5, c.y + 0.5, c.z + 0.5), (danger & 0xFFFFFF) | 0x40000000, danger, 2f, true);
				ctx.label(c.add(0, 1, 0), "Effigy ready", danger, 1f, true, true);
			} else {
				int secs = (int) ((s.readyAt - now) / 1000);
				ctx.label(c.add(0, 1, 0), effigyLabel(secs), theme.text(), 1f, true, true);
			}
		}
	}
}
