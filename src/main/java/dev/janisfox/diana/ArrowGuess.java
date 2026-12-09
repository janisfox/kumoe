package dev.janisfox.diana;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.compat.ParticlePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.phys.Vec3;

/**
 * After a burrow is dug, a thin arrow of dust particles appears two blocks above it and points at the next burrow. The
 * arrow is a straight shaft of evenly spaced particles; its direction gives a ray from the dug burrow, and the guess is
 * the grass block (with air above) whose center lies on that ray. The distance is not shown by the arrow, so among
 * several blocks on the ray the one that fits the ray best wins (the nearest if equal). Only blocks in loaded chunks can be guessed.
 */
final class ArrowGuess {
	private static final int SHAFT_PARTICLES = 20;
	private static final double SHAFT_STEP = 0.1;
	private static final double SHAFT_LENGTH = SHAFT_STEP * (SHAFT_PARTICLES - 1);
	private static final double TOLERANCE = 0.01;
	private static final long WATCH_MS = 6000;
	private static final int MIN_DISTANCE = 6, MAX_DISTANCE = 200;

	private static final List<Vec3> PARTICLES = new ArrayList<>();
	private static BlockPos origin;
	private static long watchUntil;

	private ArrowGuess() {}

	static void init() {}

	/** The player dug the burrow on {@code pos}: its arrow starts showing. */
	static void dug(BlockPos pos) {
		origin = pos;
		watchUntil = System.currentTimeMillis() + WATCH_MS;
		PARTICLES.clear();
	}

	static void burrowFound(BlockPos pos) {
		Guesses.removeNear(pos);
	}

	static void onParticle(ClientboundLevelParticlesPacket p) {
		if (origin == null || !DianaModule.ARROW_GUESS.isEnabled()) return;
		if (System.currentTimeMillis() > watchUntil) {
			origin = null;
			PARTICLES.clear();
			return;
		}
		if (ParticlePackets.particle(p).getType() != ParticleTypes.DUST) return;
		Vec3 start = new Vec3(origin.getX() + 0.5, origin.getY() + 2.0, origin.getZ() + 0.5);
		Vec3 q = new Vec3(ParticlePackets.x(p), ParticlePackets.y(p), ParticlePackets.z(p));
		if (q.distanceTo(start) > SHAFT_LENGTH + TOLERANCE) return;
		PARTICLES.add(q);
		if (PARTICLES.size() < SHAFT_PARTICLES) return;
		Vec3 dir = shaftDirection(start);
		if (dir == null) return;
		BlockPos block = along(origin, dir);
		if (block != null) {
			Guesses.add(block, "Arrow");
			origin = null;
			PARTICLES.clear();
		}
	}

	/** Direction of the arrow if the collected particles form a full shaft from {@code start}, else null. */
	private static Vec3 shaftDirection(Vec3 start) {
		for (Vec3 tip : PARTICLES) {
			if (Math.abs(tip.distanceTo(start) - SHAFT_LENGTH) > TOLERANCE) continue;
			Vec3 dir = tip.subtract(start).normalize();
			int hit = 0;
			for (int i = 0; i < SHAFT_PARTICLES; i++) {
				Vec3 point = start.add(dir.scale(SHAFT_STEP * i));
				for (Vec3 q : PARTICLES) {
					if (q.distanceTo(point) <= TOLERANCE) {
						hit++;
						break;
					}
				}
			}
			if (hit >= SHAFT_PARTICLES - 1) return dir;
		}
		return null;
	}

	/** The nearest valid block whose center lies (almost exactly) on the ray from the dug burrow's center. */
	private static BlockPos along(BlockPos from, Vec3 dir) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		Vec3 o = new Vec3(from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5);
		// Walk along the axis the ray moves fastest on, one block per step.
		double ax = Math.abs(dir.x), ay = Math.abs(dir.y), az = Math.abs(dir.z);
		int axis = ax >= ay && ax >= az ? 0 : ay >= az ? 1 : 2;
		double comp = axis == 0 ? dir.x : axis == 1 ? dir.y : dir.z;
		if (Math.abs(comp) < 0.05) return null;
		BlockPos best = null;
		double bestScore = Double.MAX_VALUE;
		for (int step = MIN_DISTANCE; step <= MAX_DISTANCE; step++) {
			double s = step * Math.signum(comp) / comp;
			Vec3 pt = o.add(dir.scale(s));
			BlockPos block = BlockPos.containing(pt);
			if (block.equals(from) || !Diana.canHoldBurrow(mc.level, block)) continue;
			Vec3 center = new Vec3(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
			Vec3 rel = center.subtract(o);
			double along = rel.dot(dir);
			double off = rel.subtract(dir.scale(along)).length();
			if (along < 1 || off > along * 3e-5 + 0.002) continue;
			double score = off / along;
			if (score < bestScore - 1e-9) {
				bestScore = score;
				best = block;
			}
		}
		return best;
	}
}
