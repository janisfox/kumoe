package dev.janisfox.mixin.slayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.slayer.MobHighlight;
import net.minecraft.world.entity.Entity;

/** Makes entities marked by {@link MobHighlight} glow client-side, in their highlight color. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
	private void kumoe$glow(CallbackInfoReturnable<Boolean> cir) {
		if (!MobHighlight.any()) return;
		Entity self = (Entity) (Object) this;
		if (self.level().isClientSide() && MobHighlight.isMarked(self.getId())) cir.setReturnValue(true);
	}

	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void kumoe$teamColor(CallbackInfoReturnable<Integer> cir) {
		if (!MobHighlight.any()) return;
		Entity self = (Entity) (Object) this;
		if (self.level().isClientSide() && MobHighlight.isMarked(self.getId())) cir.setReturnValue(MobHighlight.color(self.getId()));
	}
}
