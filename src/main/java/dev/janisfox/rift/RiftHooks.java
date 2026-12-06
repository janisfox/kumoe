package dev.janisfox.rift;

import net.minecraft.core.particles.ParticleType;

/** Entry point of the Rift particle mixin. Client thread. */
public final class RiftHooks {
	private RiftHooks() {}

	public static void onParticle(ParticleType<?> type, double x, double y, double z) {
		Motes.onParticle(type, x, y, z);
	}
}
