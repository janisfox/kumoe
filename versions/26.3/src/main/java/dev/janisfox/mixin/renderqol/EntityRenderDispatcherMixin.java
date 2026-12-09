package dev.janisfox.mixin.renderqol;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.renderqol.RenderHide;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

/** Skips entities the hide options filter out. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void kumoe$hide(Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTick, CallbackInfoReturnable<Boolean> cir) {
		if (RenderHide.hideEntity(entity, camX, camY, camZ)) cir.setReturnValue(false);
	}
}
