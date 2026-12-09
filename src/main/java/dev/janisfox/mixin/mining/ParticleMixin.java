package dev.janisfox.mixin.mining;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.compat.ParticlePackets;
import dev.janisfox.mining.ParticleHooks;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/** Reports particle packets to the mining solvers (wishing compass, precision mining). Read only. */
@Mixin(ClientPacketListener.class)
public abstract class ParticleMixin {
	/** TAIL: the method first re-queues itself onto the client thread, so only the real run gets here. */
	@Inject(method = "handleParticleEvent", at = @At("TAIL"))
	private void kumoe$onParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		ParticleHooks.onParticle(ParticlePackets.particle(packet).getType(),
			ParticlePackets.x(packet), ParticlePackets.y(packet), ParticlePackets.z(packet));
	}
}
