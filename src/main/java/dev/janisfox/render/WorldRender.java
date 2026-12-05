package dev.janisfox.render;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import dev.janisfox.Kumoe;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Drawing in the 3D world: boxes, beacon beams, floating labels and lines, optionally through walls.
 *
 * <p>Register a callback once (e.g. in {@code Module.init()}); it runs every frame while a level is rendered and gets a
 * {@link Ctx} with the drawing calls. Everything is in absolute world coordinates, colors are ARGB.
 *
 * <pre>{@code
 * WorldRender.onRender(ctx -> {
 *     BlockPos target = ...;
 *     ctx.box(new AABB(target), 0x40A78BFA, 0xFFA78BFA, 2f, true);          // translucent fill + outline, through walls
 *     ctx.beacon(target, 0xFFA78BFA);                                      // tall beam
 *     ctx.label(Vec3.atCenterOf(target).add(0, 1.5, 0), "Target", 0xFFFFFFFF, 1f, true, true);
 *     ctx.lineFromCrosshair(Vec3.atCenterOf(target), 0xFFA78BFA, 2f, true);
 * });
 * }</pre>
 *
 * <b>How it works:</b> Minecraft 26.2 separates extraction from drawing. Boxes, lines and text use the vanilla
 * {@link Gizmos} system (the same one as the debug renderers): primitives are collected during
 * {@link LevelRenderEvents#BEFORE_GIZMOS}, batched by vanilla per frame, and "through walls" maps to the gizmo
 * "always on top" group (depth test off). Beacon beams use {@link BeaconRenderer#submitBeaconBeam} through the level's
 * submit node collector; they are depth tested like vanilla beacons. Nothing here keeps state between frames, so a
 * callback that stops drawing makes things disappear immediately. Callbacks run on the render thread for the main
 * level pass only; an exception in a callback is logged (once per second at most) and does not affect other callbacks.
 */
public final class WorldRender {
	/** Labels farther away than this are moved along the view direction so they stay inside the far plane. */
	private static final double LABEL_MAX_DIST = 160;
	/** Beams widen beyond this distance so they stay visible, like the vanilla beacon does at 96. */
	private static final float BEAM_WIDEN_DIST = 96f;
	/** Base gizmo text scale (vanilla default) and the angular size factor that keeps labels readable at any distance. */
	private static final float MIN_TEXT_SCALE = 0.32f;
	private static final float TEXT_DIST_FACTOR = 0.04f;

	private static final List<Consumer<Ctx>> CALLBACKS = new CopyOnWriteArrayList<>();
	private static final Ctx CTX = new Ctx();
	private static long lastErrorLog;

	static {
		LevelRenderEvents.BEFORE_GIZMOS.register(WorldRender::frame);
	}

	private WorldRender() {}

	/** Registers a callback that draws something every frame. Safe to call from any module; never removed. */
	public static void onRender(Consumer<Ctx> callback) {
		CALLBACKS.add(callback);
	}

	private static void frame(LevelRenderContext context) {
		if (CALLBACKS.isEmpty()) return;
		CameraRenderState camera = context.levelState().cameraRenderState;
		if (camera == null || !camera.initialized) return;
		CTX.begin(context, camera);
		for (Consumer<Ctx> cb : CALLBACKS) {
			try {
				cb.accept(CTX);
			} catch (RuntimeException e) {
				long now = System.currentTimeMillis();
				if (now - lastErrorLog > 1000) {
					lastErrorLog = now;
					Kumoe.LOGGER.error("World render callback failed", e);
				}
			}
		}
		CTX.end();
	}

	/** Drawing calls for one frame. Only valid inside the callback; do not keep a reference. */
	public static final class Ctx {
		private LevelRenderContext level;
		private Vec3 cam = Vec3.ZERO;
		private Quaternionf orientation = new Quaternionf();
		private final Vector3f tmp = new Vector3f();

		private void begin(LevelRenderContext level, CameraRenderState camera) {
			this.level = level;
			this.cam = camera.pos;
			this.orientation = camera.orientation;
		}

		private void end() {
			level = null;
		}

		// ------------------------------------------------------------ queries

		/** Camera position (eye, in world coordinates). */
		public Vec3 camera() {
			return cam;
		}

		public double distanceTo(Vec3 pos) {
			return cam.distanceTo(pos);
		}

		/** Unit vector the camera looks along. */
		public Vec3 forward() {
			orientation.transform(tmp.set(0, 0, -1));
			return new Vec3(tmp.x, tmp.y, tmp.z);
		}

		// ------------------------------------------------------------ boxes

		/** Translucent solid box. {@code argb} should carry some transparency, e.g. {@code 0x40FF0000}. */
		public void filledBox(AABB box, int argb, boolean throughWalls) {
			top(Gizmos.cuboid(box, GizmoStyle.fill(argb)), throughWalls);
		}

		/** Wireframe box with the given line width (pixels, 2 is a good default). */
		public void outlineBox(AABB box, int argb, float lineWidth, boolean throughWalls) {
			top(Gizmos.cuboid(box, GizmoStyle.stroke(argb, lineWidth)), throughWalls);
		}

		/** Fill and outline in one call (cheaper than two calls). Pass 0 as a color to skip that part. */
		public void box(AABB box, int fillArgb, int strokeArgb, float lineWidth, boolean throughWalls) {
			top(Gizmos.cuboid(box, new GizmoStyle(strokeArgb, strokeArgb == 0 ? 0 : lineWidth, fillArgb)), throughWalls);
		}

		// ------------------------------------------------------------ beacon

		/**
		 * Vanilla beacon beam from the top of the block upwards (to the build limit). Depth tested, so it is hidden
		 * behind terrain like a real beacon. Alpha of {@code argb} is ignored.
		 */
		public void beacon(BlockPos pos, int argb) {
			if (level == null) return;
			float widen = Math.max(1f, (float) (cam.distanceTo(Vec3.atCenterOf(pos)) / BEAM_WIDEN_DIST));
			PoseStack pose = new PoseStack();
			pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
			float time = (Util.getMillis() % 7_200_000L) / 50f;
			BeaconRenderer.submitBeaconBeam(pose, level.submitNodeCollector(), BeaconRenderer.BEAM_LOCATION, 1f, time,
				0, BeaconRenderer.MAX_RENDER_Y, argb | 0xFF000000,
				BeaconRenderer.SOLID_BEAM_RADIUS * widen, BeaconRenderer.BEAM_GLOW_RADIUS * widen);
		}

		// ------------------------------------------------------------ lines

		public void line(Vec3 from, Vec3 to, int argb, float width, boolean throughWalls) {
			top(Gizmos.line(from, to, argb, width), throughWalls);
		}

		/** Line from the middle of the screen (just in front of the camera) to {@code to}, like a tracer. */
		public void lineFromCrosshair(Vec3 to, int argb, float width, boolean throughWalls) {
			line(cam.add(forward().scale(0.6)), to, argb, width, throughWalls);
		}

		// ------------------------------------------------------------ text

		/**
		 * Text floating at {@code pos}, always facing the camera. The size is roughly constant on screen regardless of
		 * distance ({@code scale} multiplies that size, 1 is normal); very far labels are pulled in along the view ray
		 * so they never leave the far plane. Formatting codes ({@code §}) work. The optional background is a dark
		 * translucent plate behind the text.
		 */
		public void label(Vec3 pos, String text, int argb, float scale, boolean background, boolean throughWalls) {
			Vec3 delta = pos.subtract(cam);
			double dist = delta.length();
			if (dist > LABEL_MAX_DIST) {
				pos = cam.add(delta.scale(LABEL_MAX_DIST / dist));
				dist = LABEL_MAX_DIST;
			}
			float s = (float) Math.max(MIN_TEXT_SCALE, TEXT_DIST_FACTOR * dist) * scale;
			if (background) plate(pos, text, s, throughWalls);
			top(Gizmos.billboardText(text, pos, TextGizmo.Style.forColorAndCentered(argb).withScale(s)), throughWalls);
		}

		/** Like {@link #label} with a {@link Component} (its plain string, formatting codes of styles are dropped). */
		public void label(Vec3 pos, Component text, int argb, float scale, boolean background, boolean throughWalls) {
			label(pos, text.getString(), argb, scale, background, throughWalls);
		}

		/** Dark translucent quad behind the text, in the camera plane just behind the text. */
		private void plate(Vec3 pos, String text, float s, boolean throughWalls) {
			float k = s / 16f; // world units per font pixel
			int w = Minecraft.getInstance().font.width(text);
			float x0 = -w / 2f - 2, x1 = w / 2f + 2, y0 = -1.5f, y1 = 9.5f; // font pixels, y grows downwards
			Vec3 right = new Vec3(orientation.transform(tmp.set(1, 0, 0)));
			Vec3 up = new Vec3(orientation.transform(tmp.set(0, 1, 0)));
			Vec3 back = forward().scale(k * 0.5);
			Vec3 base = pos.add(back);
			Vec3 a = corner(base, right, up, x0, y1, k);
			Vec3 b = corner(base, right, up, x1, y1, k);
			Vec3 c = corner(base, right, up, x1, y0, k);
			Vec3 d = corner(base, right, up, x0, y0, k);
			top(Gizmos.rect(a, b, c, d, GizmoStyle.fill(0x80000000)), throughWalls);
		}

		private static Vec3 corner(Vec3 base, Vec3 right, Vec3 up, float px, float py, float k) {
			return base.add(right.scale(px * k)).add(up.scale(-py * k));
		}

		private static void top(GizmoProperties props, boolean throughWalls) {
			if (throughWalls) props.setAlwaysOnTop();
		}
	}
}
