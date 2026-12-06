package dev.janisfox.events;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

/** Entry point of the events particle mixin. Client thread. */
public final class EventsHooks {
	private EventsHooks() {}

	public static void onParticle(ParticleType<?> type, double x, double y, double z) {
		if (type == ParticleTypes.HAPPY_VILLAGER) Hoppity.onParticle(x, y, z);
	}
}
