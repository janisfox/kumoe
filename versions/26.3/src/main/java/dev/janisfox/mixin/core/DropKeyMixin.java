package dev.janisfox.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.screen.ContainerHooks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;

/** Drop hook for the Q key in the world. See {@link ContainerHooks#onDropItem}. */
@Mixin(MultiPlayerGameMode.class)
public abstract class DropKeyMixin {
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void kumoe$drop(LocalPlayer player, boolean all, CallbackInfo ci) {
		if (!ContainerHooks.hasDropHooks()) return;
		if (ContainerHooks.fireDrop(player.getInventory().getSelectedItem(), all)) ci.cancel();
	}
}
