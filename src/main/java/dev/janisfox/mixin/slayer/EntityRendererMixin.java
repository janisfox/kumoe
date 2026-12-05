package dev.janisfox.mixin.slayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.slayer.DamageSplash;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** Rewrites or hides the name tag of damage splash armor stands (client side only). */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
	private void kumoe$damageTag(Entity entity, CallbackInfoReturnable<Component> cir) {
		DamageSplash.Result r = DamageSplash.process(entity);
		if (r != null) cir.setReturnValue(r.text());
	}
}
