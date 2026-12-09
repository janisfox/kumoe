package dev.janisfox.compat;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/** Read access to particle packets, whose getters differ between the supported Minecraft versions. */
public final class ParticlePackets {
	private ParticlePackets() {}

	public static ParticleOptions particle(ClientboundLevelParticlesPacket p) {
		return p.getParticle();
	}

	public static double x(ClientboundLevelParticlesPacket p) {
		return p.getX();
	}

	public static double y(ClientboundLevelParticlesPacket p) {
		return p.getY();
	}

	public static double z(ClientboundLevelParticlesPacket p) {
		return p.getZ();
	}

	public static float xDist(ClientboundLevelParticlesPacket p) {
		return p.getXDist();
	}

	public static float yDist(ClientboundLevelParticlesPacket p) {
		return p.getYDist();
	}

	public static float zDist(ClientboundLevelParticlesPacket p) {
		return p.getZDist();
	}

	/** The particles' speed. */
	public static float maxSpeed(ClientboundLevelParticlesPacket p) {
		return p.getMaxSpeed();
	}

	public static int count(ClientboundLevelParticlesPacket p) {
		return p.getCount();
	}
}
