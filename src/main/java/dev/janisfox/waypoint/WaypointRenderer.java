package dev.janisfox.waypoint;

import java.util.List;

import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.world.phys.Vec3;

/** Draws the waypoints of the current island through {@link WorldRender}. */
final class WaypointRenderer {
	private WaypointRenderer() {}

	static void init() {
		WorldRender.onRender(WaypointRenderer::render);
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!WaypointSettings.ENABLED.isEnabled() || !SkyBlock.inSkyBlock()) return;
		List<Waypoint> list = Waypoints.current();
		if (list.isEmpty()) return;

		long now = System.currentTimeMillis();
		int maxDist = WaypointSettings.MAX_DISTANCE.get();
		boolean unlimited = maxDist >= WaypointSettings.MAX_DISTANCE.max();
		int hideClose = WaypointSettings.HIDE_CLOSE.get();
		boolean through = WaypointSettings.THROUGH_WALLS.get();
		boolean beam = WaypointSettings.BEAM.isEnabled();
		boolean box = WaypointSettings.BOX.isEnabled();
		boolean label = WaypointSettings.LABEL.isEnabled();
		boolean tracer = WaypointSettings.TRACER.isEnabled();
		float scale = WaypointSettings.LABEL_SCALE.get().floatValue();
		boolean background = WaypointSettings.LABEL_BACKGROUND.get();

		for (int i = 0; i < list.size(); i++) {
			Waypoint w = list.get(i);
			if (!w.visible || w.expired(now)) continue;
			Vec3 center = w.center();
			double dist = ctx.distanceTo(center);
			if (!unlimited && dist > maxDist) continue;
			boolean close = hideClose > 0 && dist < hideClose;
			int color = w.color | 0xFF000000;

			if (box) ctx.box(w.box(), (color & 0xFFFFFF) | 0x40000000, color, 2f, through);
			if (close) continue;
			if (beam) ctx.beacon(w.pos(), color);
			if (tracer) ctx.lineFromCrosshair(center, color, 2f, through);
			if (label) ctx.label(w.labelPos(), w.label((int) Math.round(dist)), 0xFFFFFFFF, scale, background, through);
		}
	}
}
