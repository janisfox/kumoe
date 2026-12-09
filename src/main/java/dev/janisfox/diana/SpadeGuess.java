package dev.janisfox.diana;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.compat.ParticlePackets;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;

/**
 * Guesses where the spade points from its particle trail. The trail is a cubic Bezier curve: it starts one block in
 * front of the eyes, leaves along the look direction (control point 4 blocks out and 3 up), and ends on top of the
 * burrow with its last control point 3 blocks above the end. Particle {@code i} lies at {@code t = i / n} for an
 * unknown step count {@code n}. For a fixed {@code n} the burrow position enters the curve linearly, so it is solved by
 * least squares; the {@code n} with the smallest leftover error wins. At least three particles are needed to tell the
 * step counts apart. Only a marker is drawn; nothing is aimed or clicked.
 */
final class SpadeGuess {
	// The trail particles: dripping lava, 2 per packet, speed -0.5 (burrow treasure particles use speed 0.01).
	private static final double TRAIL_SPEED = -0.5;
	private static final long WINDOW_MS = 3000;
	private static final long POINT_GAP_MS = 400;
	private static final double MAX_STEP_DIST = 3.5;
	private static final double N_MIN = 2, N_MAX = 260, N_STEP = 0.05;
	/** Largest accepted distance between a particle and the fitted curve, in blocks. */
	private static final double MAX_ERROR = 0.02;

	private static final List<Vec3> POINTS = new ArrayList<>();
	private static Vec3 eye = Vec3.ZERO, look = Vec3.ZERO;
	private static long usedAt, lastPointAt;
	private static BlockPos current;

	private SpadeGuess() {}

	static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide()) used();
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) used();
			return InteractionResult.PASS;
		});
	}

	private static void used() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Diana.inHub() || !Diana.holdingSpade()) return;
		long now = System.currentTimeMillis();
		// A second use before the first trail started still shows the first trail.
		if (POINTS.isEmpty() && now - usedAt < 300) return;
		POINTS.clear();
		current = null;
		usedAt = now;
		eye = mc.player.getEyePosition();
		look = mc.player.getViewVector(1f);
	}

	static void onParticle(ClientboundLevelParticlesPacket p) {
		if (!DianaModule.SPADE_GUESS.isEnabled() || usedAt == 0) return;
		if (ParticlePackets.particle(p).getType() != ParticleTypes.DRIPPING_LAVA || ParticlePackets.count(p) != 2
			|| Math.abs(ParticlePackets.maxSpeed(p) - TRAIL_SPEED) > 0.01) return;
		long now = System.currentTimeMillis();
		if (now - usedAt > WINDOW_MS) return;
		Vec3 q = new Vec3(ParticlePackets.x(p), ParticlePackets.y(p), ParticlePackets.z(p));
		if (!POINTS.isEmpty()) {
			double d = POINTS.get(POINTS.size() - 1).distanceTo(q);
			if (d == 0 || d > MAX_STEP_DIST || now - lastPointAt > POINT_GAP_MS) return;
		}
		POINTS.add(q);
		lastPointAt = now;
		if (POINTS.size() >= 3) fit();
	}

	private static void fit() {
		Vec3 p0 = POINTS.get(0);
		// The first particle is one block from the eyes along the look the server used; trust it over the client look.
		Vec3 dir = Math.abs(p0.distanceTo(eye) - 1.0) < 0.01 ? p0.subtract(eye).normalize() : look;
		Vec3 p1 = p0.add(dir.scale(4)).add(0, 3, 0);
		int m = POINTS.size();
		double[] aw = new double[m];
		double bestErr = Double.MAX_VALUE;
		Vec3 best = null;
		for (double n = Math.max(N_MIN, m - 1); n <= N_MAX; n += N_STEP) {
			double sx = 0, sy = 0, sz = 0, sw = 0;
			for (int i = 1; i < m; i++) {
				double t = i / n, u = 1 - t;
				double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, w = c + t * t * t;
				aw[i] = w;
				Vec3 q = POINTS.get(i);
				sx += w * (q.x - (a * p0.x + b * p1.x));
				sy += w * (q.y - (a * p0.y + b * p1.y + 3 * c));
				sz += w * (q.z - (a * p0.z + b * p1.z));
				sw += w * w;
			}
			if (sw == 0) continue;
			double ex = sx / sw, ey = sy / sw, ez = sz / sw;
			double worst = 0;
			for (int i = 1; i < m; i++) {
				double t = i / n, u = 1 - t;
				double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t;
				Vec3 q = POINTS.get(i);
				double dx = a * p0.x + b * p1.x + aw[i] * ex - q.x;
				double dy = a * p0.y + b * p1.y + 3 * c + aw[i] * ey - q.y;
				double dz = a * p0.z + b * p1.z + aw[i] * ez - q.z;
				worst = Math.max(worst, dx * dx + dy * dy + dz * dz);
			}
			if (worst < bestErr) {
				bestErr = worst;
				best = new Vec3(ex, ey, ez);
			}
		}
		if (best == null || Math.sqrt(bestErr) > MAX_ERROR) return;
		BlockPos block = new BlockPos((int) Math.floor(best.x), (int) Math.round(best.y) - 1, (int) Math.floor(best.z));
		if (block.equals(current)) return;
		Guesses.removeNear(current == null ? block : current);
		current = block;
		Guesses.add(block, "Guess");
	}

	/** A real burrow showed up: guesses at the same spot are done. */
	static void burrowFound(BlockPos pos) {
		Guesses.removeNear(pos);
	}

	static void dug(BlockPos pos) {
		POINTS.clear();
		current = null;
	}
}
