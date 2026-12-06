package dev.janisfox.mixin.diana;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.diana.DianaParticles;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/** Reports particle packets to the Diana burrow finders. Read only. */
@Mixin(ClientPacketListener.class)
public abstract class ParticleMixin {
	/** TAIL: the method first re-queues itself onto the client thread, so only the real run gets here. */
	@Inject(method = "handleParticleEvent", at = @At("TAIL"))
	private void kumoe$dianaParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		DianaParticles.onParticle(packet);
	}
}
