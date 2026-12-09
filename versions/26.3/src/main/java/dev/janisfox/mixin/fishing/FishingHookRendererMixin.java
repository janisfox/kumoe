package dev.janisfox.mixin.fishing;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.fishing.FishingHooks;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.world.entity.projectile.FishingHook;

/** Skips drawing the bobbers (and lines) of other players when the feature is on. Visual only. */
@Mixin(FishingHookRenderer.class)
public abstract class FishingHookRendererMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void kumoe$hideOthers(FishingHook entity, Frustum culler, double camX, double camY, double camZ, float partialTick,
		CallbackInfoReturnable<Boolean> cir) {
		if (FishingHooks.hideBobber(entity)) cir.setReturnValue(false);
	}
}
