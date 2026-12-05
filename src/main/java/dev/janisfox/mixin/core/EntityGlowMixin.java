package dev.janisfox.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.render.Glow;
import net.minecraft.world.entity.Entity;

/** Makes entities matched by a {@link Glow} rule glow client-side, in the rule's color. */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
	private void kumoe$glow(CallbackInfoReturnable<Boolean> cir) {
		if (!Glow.any()) return;
		Entity self = (Entity) (Object) this;
		if (self.level().isClientSide() && Glow.glows(self)) cir.setReturnValue(true);
	}

	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void kumoe$teamColor(CallbackInfoReturnable<Integer> cir) {
		if (!Glow.any()) return;
		Entity self = (Entity) (Object) this;
		if (!self.level().isClientSide()) return;
		int color = Glow.color(self);
		if (color >= 0) cir.setReturnValue(color);
	}
}
