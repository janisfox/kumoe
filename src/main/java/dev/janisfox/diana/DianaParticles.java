package dev.janisfox.diana;

import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/** Entry point of the particle mixin; forwards every particle packet in the Hub to the burrow finders. Read only. */
public final class DianaParticles {
	private DianaParticles() {}

	public static void onParticle(ClientboundLevelParticlesPacket packet) {
		if (!Diana.inHub()) return;
		Burrows.onParticle(packet);
		SpadeGuess.onParticle(packet);
		ArrowGuess.onParticle(packet);
	}
}
