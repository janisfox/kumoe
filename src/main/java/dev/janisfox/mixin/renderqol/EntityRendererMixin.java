package dev.janisfox.mixin.renderqol;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.renderqol.Nametags;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** Applies the client-side player nametag tweaks. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
	private void kumoe$nametag(Entity entity, CallbackInfoReturnable<Component> cir) {
		Component original = cir.getReturnValue();
		Component result = Nametags.apply(entity, original);
		if (result != original) cir.setReturnValue(result);
	}
}
