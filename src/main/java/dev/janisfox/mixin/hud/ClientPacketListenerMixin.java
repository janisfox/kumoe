package dev.janisfox.mixin.hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.hudwidgets.TpsTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

/** Feeds world time packets to the {@link TpsTracker}. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	/** TAIL: the method first re-queues itself onto the client thread, so only the real run gets here. */
	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void kumoe$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
		TpsTracker.onTimePacket(packet.gameTime());
	}
}
