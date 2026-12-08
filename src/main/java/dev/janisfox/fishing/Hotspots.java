package dev.janisfox.fishing;

import dev.janisfox.util.LabelCache;
import java.util.ArrayList;
import java.util.List;

import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Fishing hotspots. Hypixel marks a hotspot with an armor stand named {@code HOTSPOT} above the water; it is drawn with
 * a box and label, and a warning shows when one you were close to disappears. Highlight and warn only.
 */
final class Hotspots {
	private static final int SCAN_TICKS = 10;
	/** Only hotspots this close count as "gone" when they vanish (farther ones may just be unloaded). */
	private static final double WATCH_RADIUS = 32;

	private static List<Vec3> current = List.of();
	private static int ticks;

	private Hotspots() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Hotspots::tick);
		WorldRender.onRender(Hotspots::render);
	}

	private static void tick(Minecraft mc) {
		if (++ticks < SCAN_TICKS) return;
		ticks = 0;
		if (!FishingModule.HOTSPOT.isEnabled() || mc.level == null || mc.player == null) {
			current = List.of();
			return;
		}
		List<Vec3> found = new ArrayList<>(2);
		for (Entity e : mc.level.entitiesForRendering()) {
			// Armor stand text: "HOTSPOT" (possibly with the buff on the following stands).
			if (e instanceof ArmorStand s && s.hasCustomName() && TextUtil.strip(s.getCustomName().getString()).trim().equals("HOTSPOT")) {
				found.add(s.position());
			}
		}
		if (FishingModule.HOTSPOT_GONE.get() && FishingActivity.active()) {
			for (Vec3 old : current) {
				if (old.distanceTo(mc.player.position()) > WATCH_RADIUS) continue;
				boolean still = false;
				for (Vec3 f : found) if (f.distanceToSqr(old) < 4) still = true;
				if (!still) Notify.title("Hotspot gone", "", FishingModule.ALERT_SOUND.get());
			}
		}
		current = found;
	}

	private static final LabelCache HOTSPOT_LABEL = new LabelCache("Hotspot ", "m", 512);

	private static void render(WorldRender.Ctx ctx) {
		if (!FishingModule.HOTSPOT.isEnabled()) return;
		int argb = FishingModule.HOTSPOT_COLOR.argb();
		for (Vec3 p : current) {
			ctx.box(new AABB(p.x - 1.5, p.y - 1.5, p.z - 1.5, p.x + 1.5, p.y + 0.5, p.z + 1.5), argb & 0x40FFFFFF, argb | 0xFF000000, 2f, true);
			ctx.label(p.add(0, 1.2, 0), HOTSPOT_LABEL.get((int) ctx.distanceTo(p)), argb | 0xFF000000, 1f, true, true);
		}
	}
}
