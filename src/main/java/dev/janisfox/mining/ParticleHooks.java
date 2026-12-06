package dev.janisfox.mining;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

/** Entry point of the particle mixin: forwards the few particle kinds mining solvers care about. Client thread. */
public final class ParticleHooks {
	private ParticleHooks() {}

	public static void onParticle(ParticleType<?> type, double x, double y, double z) {
		if (type == ParticleTypes.CRIT) PrecisionMining.onCrit(x, y, z);
		else if (type == ParticleTypes.HAPPY_VILLAGER) WishingCompass.onParticle(x, y, z);
	}
}
