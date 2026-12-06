package dev.janisfox.waypoint;

import java.util.List;

import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the waypoints of the current island, the temporary {@link WaypointGroup}s and the followed {@link Routes route}
 * through {@link WorldRender}. Per-frame settings are read once into static fields; nothing is allocated per waypoint.
 */
final class WaypointRenderer {
	private static int maxDist;
	private static boolean unlimited;
	private static int hideClose;
	private static boolean through;
	private static boolean beam;
	private static boolean box;
	private static boolean label;
	private static boolean tracer;
	private static int tracerMax;
	private static float scale;
	private static boolean background;
	private static int fillAlpha;
	private static float width;

	private WaypointRenderer() {}

	static void init() {
		WorldRender.onRender(WaypointRenderer::render);
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!SkyBlock.inSkyBlock()) return;
		boolean main = WaypointSettings.ENABLED.isEnabled();
		boolean routes = WaypointSettings.ROUTES.isEnabled();
		if (!main && !routes) return;
		readSettings();

		long now = System.currentTimeMillis();
		if (main) {
			List<Waypoint> list = Waypoints.current();
			for (int i = 0; i < list.size(); i++) {
				Waypoint w = list.get(i);
				if (!w.visible || w.expired(now) || !Waypoints.groupVisible(w.group)) continue;
				draw(ctx, w, w.color, beam, tracer, now);
			}
			for (WaypointGroup g : WaypointGroup.all()) {
				if (!g.activeHere() || !g.visible()) continue;
				List<Waypoint> gl = g.list();
				for (int i = 0; i < gl.size(); i++) {
					Waypoint w = gl.get(i);
					if (!w.visible || w.expired(now)) continue;
					draw(ctx, w, w.color, beam && g.beam, tracer || g.tracer, now);
				}
			}
		}
		if (routes) drawRoute(ctx, now);
	}

	private static void readSettings() {
		maxDist = WaypointSettings.MAX_DISTANCE.get();
		unlimited = maxDist >= WaypointSettings.MAX_DISTANCE.max();
		hideClose = WaypointSettings.HIDE_CLOSE.get();
		through = WaypointSettings.THROUGH_WALLS.get();
		beam = WaypointSettings.BEAM.isEnabled();
		box = WaypointSettings.BOX.isEnabled();
		label = WaypointSettings.LABEL.isEnabled();
		tracer = WaypointSettings.TRACER.isEnabled();
		tracerMax = WaypointSettings.TRACER_MAX.get();
		scale = WaypointSettings.LABEL_SCALE.get().floatValue();
		background = WaypointSettings.LABEL_BACKGROUND.get();
		fillAlpha = Math.round(WaypointSettings.BOX_OPACITY.get() * 2.55f) << 24;
		width = WaypointSettings.LINE_WIDTH.get().floatValue();
	}

	private static void draw(WorldRender.Ctx ctx, Waypoint w, int argb, boolean beamOn, boolean tracerOn, long now) {
		Vec3 center = w.center();
		double dist = ctx.distanceTo(center);
		if (!unlimited && dist > maxDist) return;
		boolean close = hideClose > 0 && dist < hideClose;
		int color = argb | 0xFF000000;

		if (box) ctx.box(w.box(), fillAlpha == 0 ? 0 : (color & 0xFFFFFF) | fillAlpha, color, width, through);
		if (close) return;
		if (beamOn) ctx.beacon(w.pos(), color);
		if (tracerOn && (tracerMax >= WaypointSettings.TRACER_MAX.max() || dist <= tracerMax)) ctx.lineFromCrosshair(center, color, width, through);
		if (label) ctx.label(w.labelPos(), w.label((int) Math.round(dist)), 0xFFFFFFFF, scale, background, through);
	}

	// ---------------------------------------------------------------- routes

	private static String routeLabel = "";
	private static int routeLabelDist = -1;
	private static int routeLabelIndex = -1;
	private static Waypoint routeLabelFor;

	private static void drawRoute(WorldRender.Ctx ctx, long now) {
		Waypoint next = Routes.next();
		if (next == null) return;
		Routes.Route r = Routes.active();
		int color = next.color | 0xFF000000;
		Vec3 center = next.center();
		double dist = ctx.distanceTo(center);

		ctx.box(next.box(), (color & 0xFFFFFF) | 0x40000000, color, width, through);
		if (hideClose <= 0 || dist >= hideClose) {
			ctx.beacon(next.pos(), color);
			int d = (int) Math.round(dist);
			if (routeLabelFor != next || routeLabelDist != d || routeLabelIndex != Routes.index()) {
				routeLabelFor = next;
				routeLabelDist = d;
				routeLabelIndex = Routes.index();
				routeLabel = r.name + " §7" + (Routes.index() + 1) + "/" + r.points.size() + " [" + d + "m]";
			}
			ctx.label(next.labelPos(), routeLabel, 0xFFFFFFFF, scale, background, through);
		}
		if (WaypointSettings.ROUTE_LINE.get()) ctx.lineFromCrosshair(center, color, width, through);

		int preview = WaypointSettings.ROUTE_PREVIEW.get();
		Vec3 prev = center;
		for (int i = 1; i <= preview; i++) {
			Waypoint w = Routes.after(i);
			if (w == null) break;
			Vec3 c = w.center();
			ctx.line(prev, c, (color & 0xFFFFFF) | 0xA0000000, Math.max(1f, width - 1f), through);
			ctx.box(w.box(), 0, (color & 0xFFFFFF) | 0x80000000, 1f, through);
			prev = c;
		}
	}
}
