package dev.janisfox.mixin.diana;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.diana.DianaSounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

/** Drops the stray music sounds that play while a spade is held in the Hub, when the player asked for it. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void kumoe$muteSpade(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (DianaSounds.shouldMute(instance)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
	}
}
