package dev.janisfox.mixin.menus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.menus.CustomMenus;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

/**
 * Lets {@link CustomMenus} open a Kumoe screen instead of the vanilla chest screen for Hypixel menus it knows. Injected
 * right before {@code MenuScreens.create}, i.e. after the packet was moved onto the client thread.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handleOpenScreen", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/MenuScreens;create(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/Minecraft;ILnet/minecraft/network/chat/Component;)V"),
		cancellable = true)
	private void kumoe$customMenu(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
		if (CustomMenus.tryOpen(packet.getType(), packet.getContainerId(), packet.getTitle())) ci.cancel();
	}
}
