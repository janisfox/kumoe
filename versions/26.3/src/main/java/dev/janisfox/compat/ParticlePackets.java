package dev.janisfox.compat;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/** Read access to particle packets, whose getters differ between the supported Minecraft versions. */
public final class ParticlePackets {
	private ParticlePackets() {}

	public static ParticleOptions particle(ClientboundLevelParticlesPacket p) {
		return p.particle();
	}

	public static double x(ClientboundLevelParticlesPacket p) {
		return p.x();
	}

	public static double y(ClientboundLevelParticlesPacket p) {
		return p.y();
	}

	public static double z(ClientboundLevelParticlesPacket p) {
		return p.z();
	}

	public static float xDist(ClientboundLevelParticlesPacket p) {
		return p.xDist();
	}

	public static float yDist(ClientboundLevelParticlesPacket p) {
		return p.yDist();
	}

	public static float zDist(ClientboundLevelParticlesPacket p) {
		return p.zDist();
	}

	/** The particles' speed (on the X axis; packets in the old single-speed format use the same speed on all axes). */
	public static float maxSpeed(ClientboundLevelParticlesPacket p) {
		return p.xMaxSpeed();
	}

	public static int count(ClientboundLevelParticlesPacket p) {
		return p.count();
	}
}
