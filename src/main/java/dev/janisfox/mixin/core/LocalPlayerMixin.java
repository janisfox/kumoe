package dev.janisfox.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.screen.ContainerHooks;
import net.minecraft.client.player.LocalPlayer;

/** Drop hook for the Q key in the world. See {@link ContainerHooks#onDropItem}. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true)
	private void kumoe$drop(boolean all, CallbackInfoReturnable<Boolean> cir) {
		if (!ContainerHooks.hasDropHooks()) return;
		LocalPlayer self = (LocalPlayer) (Object) this;
		if (ContainerHooks.fireDrop(self.getInventory().getSelectedItem(), all)) cir.setReturnValue(false);
	}
}
